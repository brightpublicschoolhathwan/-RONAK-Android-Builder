require("dotenv").config();
const express = require("express");
const crypto = require("node:crypto");

const app = express();
const PORT = Number(process.env.PORT || 3000);
const VERIFY_TOKEN = process.env.META_VERIFY_TOKEN;
const APP_SECRET = process.env.META_APP_SECRET;

// Keep the raw request body so Meta's signature can be checked before parsing.
app.get("/health", (_req, res) => {
  res.json({ ok: true, service: "RONAK AI TEAM webhook", mode: "draft-only" });
});

app.get("/webhook", (req, res) => {
  const mode = req.query["hub.mode"];
  const token = req.query["hub.verify_token"];
  const challenge = req.query["hub.challenge"];

  if (mode === "subscribe" && VERIFY_TOKEN && token === VERIFY_TOKEN) {
    return res.status(200).send(String(challenge || ""));
  }
  return res.sendStatus(403);
});

app.post(
  "/webhook",
  express.raw({ type: "application/json", limit: "1mb" }),
  (req, res) => {
    const signature = req.get("x-hub-signature-256");

    if (APP_SECRET) {
      const expected =
        "sha256=" +
        crypto.createHmac("sha256", APP_SECRET).update(req.body).digest("hex");
      const a = Buffer.from(signature || "");
      const b = Buffer.from(expected);
      if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
        return res.sendStatus(401);
      }
    } else {
      console.warn("META_APP_SECRET is not configured; webhook signature check is disabled.");
    }

    let event;
    try {
      event = JSON.parse(req.body.toString("utf8"));
    } catch {
      return res.status(400).json({ error: "Invalid JSON" });
    }

    // Privacy-first starter: do not save message text or user identifiers.
    // Connect an approved AI provider here later to create a reply draft.
    const entryCount = Array.isArray(event.entry) ? event.entry.length : 0;
    console.log("Webhook received; entries:", entryCount, "— no message sent.");
    return res.sendStatus(200);
  }
);

app.listen(PORT, () => {
  console.log(`RONAK AI TEAM webhook listening on port ${PORT}`);
});
