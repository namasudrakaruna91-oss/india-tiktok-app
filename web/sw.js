const CACHE_NAME = "kabrazo-pwa-v21";
const APP_SHELL = [
  "./",
  "./index.html",
  "./watch.html",
  "./manifest.webmanifest",
  "./css/styles.css",
  "./js/config.js",
  "./js/uploader.js",
  "./js/app.js",
  "./assets/favicon.png",
  "./assets/apple-touch-icon.png",
  "./assets/icon-192.png",
  "./assets/icon-512.png",
  "./assets/icon-maskable-512.png",
  "./assets/login-poster.jpg",
  "./assets/poster-mumbai.jpg",
  "./assets/poster-fitness.jpg",
  "./assets/poster-music.jpg"
];

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME).then((cache) => cache.addAll(APP_SHELL)).then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k)))
    ).then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  const req = event.request;
  if (req.method !== "GET") return;

  const url = new URL(req.url);

  // Never intercept Firebase, Google Auth, Cloudinary, iTunes, or video byte-range requests
  const isExternal = url.origin !== self.location.origin;
  const isVideoOrApk = req.headers.has("range") || url.pathname.endsWith(".mp4") || url.pathname.endsWith(".webm") || url.pathname.endsWith(".mov") || url.pathname.endsWith(".apk");
  if (isExternal || isVideoOrApk) return;

  event.respondWith(
    caches.match(req).then((cached) => {
      if (cached) {
        // Refresh app shell in background without blocking load
        fetch(req).then((res) => {
          if (res && res.ok) {
            caches.open(CACHE_NAME).then((cache) => cache.put(req, res.clone()));
          }
        }).catch(() => {});
        return cached;
      }
      return fetch(req).then((res) => {
        if (res && res.ok) {
          const clone = res.clone();
          caches.open(CACHE_NAME).then((cache) => cache.put(req, clone));
        }
        return res;
      }).catch(() => {
        if (req.mode === "navigate") {
          return caches.match("./index.html");
        }
        return new Response("Offline", { status: 503, statusText: "Offline" });
      });
    })
  );
});
