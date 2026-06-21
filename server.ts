import express from "express";
import path from "path";
import { createServer as createViteServer } from "vite";
import dotenv from "dotenv";
import apiRouter from "./src/server/api.js";
import { loadDB } from "./src/server/db.js";

// Load environment variables
dotenv.config();

async function startServer() {
  const app = express();
  const PORT = 3000;

  // Initialize DB on boot
  console.log("[AegisAI Server] Initializing Local JSON Database...");
  loadDB();

  // Parse JSON payloads
  app.use(express.json());

  // Mount full-stack API endpoints
  app.use("/api", apiRouter);

  // Health endpoint checks
  app.get("/api/health", (req, res) => {
    res.json({ status: "healthy", timestamp: new Date().toISOString() });
  });

  // Setup Vite development middleware OR serve built static assets
  if (process.env.NODE_ENV !== "production") {
    console.log("[AegisAI Server] Integrating Vite middleware (Development Mode)...");
    const vite = await createViteServer({
      server: { middlewareMode: true },
      appType: "spa"
    });
    app.use(vite.middlewares);
  } else {
    console.log("[AegisAI Server] Serving Static Production Files...");
    const distPath = path.join(process.cwd(), "dist");
    
    // Serve static files
    app.use(express.static(distPath));
    
    // SPA routing fallback
    app.get("*", (req, res) => {
      res.sendFile(path.join(distPath, "index.html"));
    });
  }

  app.listen(PORT, "0.0.0.0", () => {
    console.log(`[AegisAI MVP] Server successfully active on http://0.0.0.0:${PORT}`);
  });
}

startServer().catch((err) => {
  console.error("Critical: Failed to boot AegisAI startup server", err);
});
