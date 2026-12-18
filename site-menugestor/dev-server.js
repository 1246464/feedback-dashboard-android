const http = require("http");
const fs = require("fs");
const path = require("path");
const { createCensusApi, demoStore, firebaseStore } = require("../scripts/lib/censo-painel");

const root = __dirname;
const port = Number(process.env.PORT || 5500);
const host = process.env.CENSO_PAINEL_HOST || "127.0.0.1";
const demo = !process.env.CENSO_DATABASE_URL;
if (demo && host !== "127.0.0.1") throw new Error("O servidor fictício fica restrito ao computador local.");
const censusApi = createCensusApi(demo ? demoStore() : firebaseStore(process.env), {
  allowedOrigin: demo ? undefined : process.env.CENSO_PAINEL_ORIGIN
});

const contentTypes = {
  ".html": "text/html; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".js": "text/javascript; charset=utf-8",
  ".png": "image/png",
  ".jpg": "image/jpeg",
  ".jpeg": "image/jpeg",
  ".svg": "image/svg+xml"
};

http.createServer((req, res) => {
  let requestPath;
  try {
    requestPath = decodeURIComponent(req.url.split("?")[0]);
  } catch {
    res.writeHead(400);
    return res.end("Invalid URL");
  }
  const censusRoute = /^\/api\/censo-painel\/([a-z-]+)$/.exec(requestPath);
  if (censusRoute) return censusApi(req, res, censusRoute[1]);
  if (requestPath === "/") {
    requestPath = "/index.html";
  }

  const filePath = path.normalize(path.join(root, requestPath));
  if (!filePath.startsWith(root + path.sep)) {
    res.writeHead(403);
    res.end("Forbidden");
    return;
  }

  fs.readFile(filePath, (error, data) => {
    if (error) {
      res.writeHead(404);
      res.end("Not found");
      return;
    }

    res.writeHead(200, {
      "Content-Type": contentTypes[path.extname(filePath)] || "application/octet-stream"
    });
    res.end(data);
  });
}).listen(port, host, () => {
  console.log(`MenuGestor site running at http://${host}:${port}`);
});
