import express from "express";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const app = express();
const PORT = Number(process.env.PORT) || 3000;
const HOST = "0.0.0.0";
const staticRoot = path.resolve(__dirname);

app.get("/status.json", (_req, res) => {
  res.setHeader("Cache-Control", "no-store");
  res.sendFile(path.join(staticRoot, "status.json"));
});

app.use(
  express.static(staticRoot, {
    dotfiles: "ignore",
    index: "index.html"
  })
);

app.use((_req, res) => {
  res.sendFile(path.join(staticRoot, "index.html"));
});

app.listen(PORT, HOST, () => {
  console.log(`Runa server listening on http://${HOST}:${PORT}`);
});
