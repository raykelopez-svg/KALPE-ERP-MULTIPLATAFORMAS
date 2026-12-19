#!/usr/bin/env node
/**
 * Operational helper to grant or revoke the `kalpeSuperAdmin` Firebase Auth custom claim.
 * Usage:
 *   GOOGLE_APPLICATION_CREDENTIALS=/path/to/serviceAccount.json node scripts/set-super-admin.js <UID_OR_EMAIL> true
 */
const admin = require("firebase-admin");

async function main() {
  const target = process.argv[2];
  const enable = process.argv[3] !== "false";
  if (!target) {
    console.error("Usage: node scripts/set-super-admin.js <uid-or-email> [true|false]");
    process.exit(1);
  }
  admin.initializeApp();
  const user = target.includes("@")
    ? await admin.auth().getUserByEmail(target)
    : await admin.auth().getUser(target);
  const existingClaims = user.customClaims || {};
  await admin.auth().setCustomUserClaims(user.uid, {
    ...existingClaims,
    kalpeSuperAdmin: enable,
  });
  console.log(`Updated kalpeSuperAdmin=${enable} for ${user.uid} (${user.email || "no-email"}).`);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
