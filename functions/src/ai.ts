import { onCall, HttpsError } from "firebase-functions/v2/https";
import { FieldValue } from "firebase-admin/firestore";
import * as logger from "firebase-functions/logger";
import { REGION, assertAuthenticated, getDb } from "./config";

const MAX_AI_PARTS = 6;
const MAX_INLINE_DATA_CHARS = 5_600_000;
const DAILY_LIMIT_FREE = 30;
const DAILY_LIMIT_PAID = 250;
const ALLOWED_AI_MIME_TYPES = new Set([
  "image/jpeg",
  "image/png",
  "image/webp",
  "application/pdf",
  "audio/mpeg",
  "audio/mp3",
  "audio/wav",
  "audio/mp4",
  "audio/aac",
  "audio/ogg",
  "text/plain",
  "text/csv",
]);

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
    if (rawParts.length > MAX_AI_PARTS) {
      throw new HttpsError(
        "invalid-argument",
        `Se permiten máximo ${MAX_AI_PARTS} partes por consulta IA.`
      );
    }
    const cleanParts: IncomingAiPart[] = rawParts
      .map((p): IncomingAiPart | null => {
        if (p?.inlineData?.data && p?.inlineData?.mimeType) {
          const mime = String(p.inlineData.mimeType).trim().toLowerCase();
          const b64 = String(p.inlineData.data);
          if (!ALLOWED_AI_MIME_TYPES.has(mime)) {
            throw new HttpsError(
              "invalid-argument",
              `Tipo de adjunto no soportado para IA: ${mime}`
            );
          }
          if (b64.length > MAX_INLINE_DATA_CHARS) {
            throw new HttpsError(
              "invalid-argument",
              "El adjunto supera el límite de tamaño permitido (~4 MB) para análisis IA."
            );
          }
          return {
            inlineData: {
              mimeType: mime,
              data: b64,
            },
          };
        }
        if (typeof p?.text === "string" && p.text.trim()) {
          return { text: p.text.slice(0, 40_000) };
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

    // Enforce atomic daily quota in /users/{uid}/ai_usage/{YYYY-MM-DD}
    const db = getDb();
    let dailyLimit = DAILY_LIMIT_FREE;
    if (request.auth?.token?.kalpeSuperAdmin === true) {
      dailyLimit = DAILY_LIMIT_PAID;
    } else {
      try {
        const wsSnap = await db
          .collection("workspaces")
          .where("memberUids", "array-contains", uid)
          .limit(10)
          .get();
        const hasPaidPlan = wsSnap.docs.some((doc) => {
          const tier = String(doc.get("planTier") ?? "FREE").toUpperCase();
          return tier === "PRO" || tier === "ENTERPRISE";
        });
        if (hasPaidPlan) {
          dailyLimit = DAILY_LIMIT_PAID;
        }
      } catch (err) {
        logger.warn("Could not inspect planTier for AI quota; defaulting to FREE", { uid, err });
      }
    }

    const dayKey = new Date().toISOString().slice(0, 10);
    const usageRef = db.collection("users").doc(uid).collection("ai_usage").doc(dayKey);
    await db.runTransaction(async (tx) => {
      const snap = await tx.get(usageRef);
      const currentCount = Number(snap.get("count") ?? 0);
      if (currentCount >= dailyLimit) {
        throw new HttpsError(
          "resource-exhausted",
          `Alcanzaste tu cuota diaria de ${dailyLimit} consultas IA (${dailyLimit === DAILY_LIMIT_FREE ? "Plan FREE" : "Plan PRO/ENTERPRISE"}). Intenta mañana.`
        );
      }
      tx.set(
        usageRef,
        {
          date: dayKey,
          count: currentCount + 1,
          limit: dailyLimit,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    });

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
