import { onCall, HttpsError } from "firebase-functions/v2/https";
import * as logger from "firebase-functions/logger";
import { REGION, assertAuthenticated } from "./config";

interface IncomingAiPart {
  text?: string;
  inlineData?: {
    mimeType: string;
    data: string;
  };
}

interface KalpeAiRequestData {
  model?: string;
  systemInstruction?: string;
  parts?: IncomingAiPart[];
  responseMimeType?: string;
  maxOutputTokens?: number;
  thinkingLevel?: string;
}

function resolveFirebaseProjectId(): string {
  if (process.env.GCLOUD_PROJECT) return process.env.GCLOUD_PROJECT;
  if (process.env.GCP_PROJECT) return process.env.GCP_PROJECT;
  try {
    const raw = process.env.FIREBASE_CONFIG;
    if (raw && raw.startsWith("{")) {
      const parsed = JSON.parse(raw) as { projectId?: string };
      if (parsed.projectId) return parsed.projectId;
    }
  } catch {
    // ignore
  }
  return "gen-lang-client-0897966859";
}

const DEFAULT_PROJECT_ID = resolveFirebaseProjectId();

async function fetchMetadataAccessToken(): Promise<string | null> {
  try {
    const res = await fetch(
      "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token",
      {
        headers: { "Metadata-Flavor": "Google" },
      }
    );
    if (!res.ok) return null;
    const json = (await res.json()) as { access_token?: string };
    return json.access_token || null;
  } catch {
    return null;
  }
}

function extractTextFromCandidatePayload(payload: unknown): string {
  const data = payload as {
    candidates?: Array<{
      content?: { parts?: Array<{ text?: string; thought?: boolean }> };
    }>;
  };
  const parts = data?.candidates?.[0]?.content?.parts;
  if (!Array.isArray(parts)) return "";
  return parts
    .filter((p) => !p?.thought && typeof p?.text === "string")
    .map((p) => p.text || "")
    .join("")
    .trim();
}

function buildModelCandidates(requested?: string): string[] {
  const clean = String(requested || "").trim();
  const list = [
    clean,
    "gemini-2.5-flash",
    "gemini-2.5-flash-lite",
    "gemini-2.0-flash",
  ].filter(Boolean);
  return Array.from(new Set(list));
}

async function callVertexWithAdc(params: {
  token: string;
  projectId: string;
  model: string;
  systemInstruction?: string;
  parts: IncomingAiPart[];
  responseMimeType?: string;
  maxOutputTokens: number;
}): Promise<{ ok: boolean; status: number; text: string; errorDetail: string }> {
  const locations = ["global", "us-central1"];
  let lastStatus = 500;
  let lastErr = "";

  const generationConfig: Record<string, unknown> = {
    maxOutputTokens: params.maxOutputTokens,
  };
  if (params.responseMimeType) {
    generationConfig.responseMimeType = params.responseMimeType;
  }

  const body: Record<string, unknown> = {
    contents: [
      {
        role: "user",
        parts: params.parts,
      },
    ],
    generationConfig,
  };
  if (params.systemInstruction) {
    body.systemInstruction = {
      role: "system",
      parts: [{ text: params.systemInstruction }],
    };
  }

  for (const loc of locations) {
    const host =
      loc === "global"
        ? "aiplatform.googleapis.com"
        : `${loc}-aiplatform.googleapis.com`;
    const url = `https://${host}/v1/projects/${params.projectId}/locations/${loc}/publishers/google/models/${encodeURIComponent(
      params.model
    )}:generateContent`;

    try {
      const res = await fetch(url, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${params.token}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify(body),
      });
      const rawText = await res.text();
      if (!res.ok) {
        lastStatus = res.status;
        lastErr = rawText.slice(0, 350);
        if (res.status === 404) continue;
        return { ok: false, status: res.status, text: "", errorDetail: lastErr };
      }
      const parsed = JSON.parse(rawText);
      const out = extractTextFromCandidatePayload(parsed);
      if (out) {
        return { ok: true, status: 200, text: out, errorDetail: "" };
      }
      lastErr = "El modelo Vertex AI devolvió respuesta vacía.";
    } catch (err) {
      lastErr = err instanceof Error ? err.message : String(err);
    }
  }

  return { ok: false, status: lastStatus, text: "", errorDetail: lastErr };
}

async function callGeminiDeveloperApi(params: {
  apiKey: string;
  model: string;
  systemInstruction?: string;
  parts: IncomingAiPart[];
  responseMimeType?: string;
  maxOutputTokens: number;
}): Promise<{ ok: boolean; status: number; text: string; errorDetail: string }> {
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(
    params.model
  )}:generateContent?key=${encodeURIComponent(params.apiKey)}`;

  const generationConfig: Record<string, unknown> = {
    maxOutputTokens: params.maxOutputTokens,
  };
  if (params.responseMimeType) {
    generationConfig.responseMimeType = params.responseMimeType;
  }

  const body: Record<string, unknown> = {
    contents: [
      {
        role: "user",
        parts: params.parts,
      },
    ],
    generationConfig,
  };
  if (params.systemInstruction) {
    body.systemInstruction = {
      parts: [{ text: params.systemInstruction }],
    };
  }

  try {
    const res = await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body),
    });
    const rawText = await res.text();
    if (!res.ok) {
      return {
        ok: false,
        status: res.status,
        text: "",
        errorDetail: rawText.slice(0, 350),
      };
    }
    const parsed = JSON.parse(rawText);
    const out = extractTextFromCandidatePayload(parsed);
    if (!out) {
      return {
        ok: false,
        status: 502,
        text: "",
        errorDetail: "Gemini API devolvió una respuesta vacía.",
      };
    }
    return { ok: true, status: 200, text: out, errorDetail: "" };
  } catch (err) {
    return {
      ok: false,
      status: 502,
      text: "",
      errorDetail: err instanceof Error ? err.message : String(err),
    };
  }
}

/**
 * Authenticated Cloud Function Gen 2 AI gateway for Kálpe ERP (Desktop, Web, iOS & Android fallback).
 * Ensures users signed in via Firebase Auth never get blocked by client App Check localhost/reCAPTCHA 401s.
 */
export const kalpeAiProxy = onCall(
  {
    region: REGION,
    timeoutSeconds: 120,
    memory: "512MiB",
  },
  async (request) => {
    const uid = assertAuthenticated(request);
    const data = (request.data || {}) as KalpeAiRequestData;
    const rawParts = Array.isArray(data.parts) ? data.parts : [];
    const cleanParts: IncomingAiPart[] = rawParts
      .map((p): IncomingAiPart | null => {
        if (p?.inlineData?.data && p?.inlineData?.mimeType) {
          return {
            inlineData: {
              mimeType: String(p.inlineData.mimeType),
              data: String(p.inlineData.data),
            },
          };
        }
        if (typeof p?.text === "string" && p.text.trim()) {
          return { text: p.text };
        }
        return null;
      })
      .filter((x): x is IncomingAiPart => x !== null);

    if (cleanParts.length === 0) {
      throw new HttpsError(
        "invalid-argument",
        "Debes enviar al menos un prompt o documento para analizar."
      );
    }

    const maxOutputTokens = Math.max(
      256,
      Math.min(8192, Number(data.maxOutputTokens || 4096))
    );
    const systemInstruction = data.systemInstruction
      ? String(data.systemInstruction)
      : undefined;
    const responseMimeType = data.responseMimeType
      ? String(data.responseMimeType)
      : undefined;

    const candidates = buildModelCandidates(data.model);
    const geminiKey = (process.env.GEMINI_API_KEY || "").trim();
    const errors: string[] = [];

    // 1. Try built-in Vertex AI with Service Account ADC (no API key required)
    const adcToken = await fetchMetadataAccessToken();
    if (adcToken) {
      for (const model of candidates) {
        const res = await callVertexWithAdc({
          token: adcToken,
          projectId: DEFAULT_PROJECT_ID,
          model,
          systemInstruction,
          parts: cleanParts,
          responseMimeType,
          maxOutputTokens,
        });
        if (res.ok && res.text) {
          logger.info("kalpeAiProxy served via Vertex AI ADC", { uid, model });
          return { text: res.text, model, provider: "vertex_adc" };
        }
        errors.push(`Vertex(${model}): HTTP ${res.status} ${res.errorDetail}`);
        // If permission denied on Vertex API itself (403/401), no need to retry other models on Vertex
        if (res.status === 401 || res.status === 403) break;
      }
    } else {
      errors.push("Metadata ADC token no disponible en este entorno.");
    }

    // 2. Fallback to GEMINI_API_KEY if configured on Cloud Functions environment
    if (geminiKey) {
      for (const model of candidates) {
        const res = await callGeminiDeveloperApi({
          apiKey: geminiKey,
          model,
          systemInstruction,
          parts: cleanParts,
          responseMimeType,
          maxOutputTokens,
        });
        if (res.ok && res.text) {
          logger.info("kalpeAiProxy served via Gemini Developer API", {
            uid,
            model,
          });
          return { text: res.text, model, provider: "gemini_api" };
        }
        errors.push(`Gemini(${model}): HTTP ${res.status} ${res.errorDetail}`);
      }
    }

    logger.error("kalpeAiProxy failed across all providers", { uid, errors });
    throw new HttpsError(
      "failed-precondition",
      `No se pudo completar la consulta IA en la nube (${errors.slice(0, 2).join(" | ")}). ` +
        "Verifica en Google Cloud Console que la API 'aiplatform.googleapis.com' (Vertex AI) esté habilitada o configura GEMINI_API_KEY en Cloud Functions."
    );
  }
);
