import { initializeApp } from "https://www.gstatic.com/firebasejs/11.1.0/firebase-app.js";
import {
  getAuth,
  GoogleAuthProvider,
  onAuthStateChanged,
  signInWithPopup,
  signInWithRedirect,
  getRedirectResult,
  signOut,
} from "https://www.gstatic.com/firebasejs/11.1.0/firebase-auth.js";
import {
  getFirestore,
  collection,
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  query,
  where,
  onSnapshot,
  serverTimestamp,
  increment,
} from "https://www.gstatic.com/firebasejs/11.1.0/firebase-firestore.js";
import {
  getStorage,
  ref as storageRef,
  uploadBytesResumable,
  getDownloadURL,
} from "https://www.gstatic.com/firebasejs/11.1.0/firebase-storage.js";

import {
  FIREBASE_CONFIG,
  FIRESTORE_DATABASE_ID,
  OWNER_EMAIL,
  DEFAULT_APK_DOWNLOAD_URL,
  CATEGORIES,
  LANGUAGES,
  ITUNES_SEARCH_URL,
  PREVIEW_VIDEOS,
  UPLOAD_LIMITS,
  resolvePoster,
} from "./config.js";
import {
  uploadVideoToCloudinary,
  validateVideoFile,
  formatBytes,
  formatBytesProgress,
  saveLastUploadLog,
  getLastUploadLog,
  clearLastUploadLog,
} from "./uploader.js";

// Initialize exact existing Firebase project & named Firestore database
const firebaseApp = initializeApp(FIREBASE_CONFIG);
const auth = getAuth(firebaseApp);
const db = getFirestore(firebaseApp, FIRESTORE_DATABASE_ID);
const storage = getStorage(firebaseApp);
const googleProvider = new GoogleAuthProvider();
googleProvider.setCustomParameters({ prompt: "select_account" });

// Global App State
const state = {
  user: null,
  profile: null,
  ownerMode: false,
  isOwner: false,
  currentTab: "home",
  pendingSharedVideoId: new URLSearchParams(window.location.search).get("v") || new URLSearchParams(window.location.search).get("id") || "",
  deferredInstallPrompt: null,
  soundEnabled: false,
  autoScrollEnabled: false,
  approvedVideos: [],
  myVideos: [],
  allVideosForOwner: [],
  profiles: [],
  myLikes: new Set(),
  mySaves: new Set(),
  myFollows: new Set(),
  notifications: [],
  exploreTab: "videos",
  exploreQuery: "",
  exploreLanguage: "all",
  exploreCategory: "All",
  profileTab: "videos",
  ownerFilter: "pending",
  selectedMusic: null,
  pickedVideoFile: null,
  selectedPoster: "mumbai",
  isUploading: false,
  activeCommentsVideoId: null,
  commentsUnsub: null,
  playingPreviewUrl: "",
  unsubs: [],
  feedObserver: null,
};

// DOM helper
const $ = (id) => document.getElementById(id);

function escapeHtml(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function formatCount(n) {
  const num = Math.max(0, Number(n) || 0);
  if (num >= 1_000_000) return `${(num / 1_000_000).toFixed(1)}M`;
  if (num >= 1_000) return `${(num / 1_000).toFixed(1)}K`;
  return String(num);
}

function safeId(raw) {
  return String(raw || "").replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 128) || "id";
}

function showToast(msg, duration = 2600) {
  const el = $("toast");
  el.textContent = msg;
  el.classList.remove("hidden");
  clearTimeout(showToast._t);
  showToast._t = setTimeout(() => el.classList.add("hidden"), duration);
}

function getAllFeedVideos() {
  const hiddenStatuses = new Set(["removed", "rejected", "hidden", "draft"]);
  const byId = new Map();
  for (const v of state.approvedVideos) {
    if (!v?.id) continue;
    const status = String(v.status || "").trim().toLowerCase();
    if (hiddenStatuses.has(status)) continue;
    const existing = byId.get(v.id);
    if (!existing || status === "approved") {
      byId.set(v.id, v);
    }
  }
  const uid = state.user?.uid || "";
  for (const v of state.myVideos || []) {
    if (!v?.id || byId.has(v.id)) continue;
    const status = String(v.status || "").trim().toLowerCase();
    const isOwn = !uid || v.userId === uid;
    if (isOwn && !hiddenStatuses.has(status)) {
      byId.set(v.id, v);
    }
  }
  const live = [...byId.values()].sort((a, b) => {
    const at = a.createdAt?.seconds || (typeof a.createdAtMs === "number" ? a.createdAtMs / 1000 : 0);
    const bt = b.createdAt?.seconds || (typeof b.createdAtMs === "number" ? b.createdAtMs / 1000 : 0);
    return bt - at;
  });
  const liveIds = new Set(live.map((v) => v.id));
  const combined = [...live, ...PREVIEW_VIDEOS.filter((p) => !liveIds.has(p.id))];
  if (state.pendingSharedVideoId) {
    const idx = combined.findIndex((v) => v.id === state.pendingSharedVideoId);
    if (idx > 0) {
      const [item] = combined.splice(idx, 1);
      combined.unshift(item);
    }
  }
  return combined;
}

// --- PWA Registration & Install Prompt ---
async function loadLatestApkDownloadLink() {
  const btn = $("download-apk-btn");
  if (!btn) return;
  let targetUrl = DEFAULT_APK_DOWNLOAD_URL;
  try {
    const snap = await getDoc(doc(db, "AppUpdateConfig", "latest"));
    const remoteUrl = snap.exists() ? String(snap.data()?.downloadUrl || "").trim() : "";
    if (/^https?:\/\//i.test(remoteUrl)) {
      targetUrl = remoteUrl;
    }
  } catch {
    // Use default GitHub Release APK URL
  }
  btn.href = targetUrl;
  btn.removeAttribute("download");
  btn.target = "_blank";
  btn.rel = "noopener";
}

function registerServiceWorker() {
  loadLatestApkDownloadLink();
  if ("serviceWorker" in navigator) {
    navigator.serviceWorker.register("./sw.js").catch((err) => {
      console.warn("SW registration skipped:", err?.message || err);
    });
  }
}

window.addEventListener("beforeinstallprompt", (e) => {
  e.preventDefault();
  state.deferredInstallPrompt = e;
  $("auth-install-btn").classList.remove("hidden");
  $("profile-install-btn").classList.remove("hidden");
  if (!sessionStorage.getItem("kabrazo_install_dismissed")) {
    $("install-banner").classList.remove("hidden");
  }
});

window.addEventListener("appinstalled", () => {
  state.deferredInstallPrompt = null;
  $("install-banner").classList.add("hidden");
  $("auth-install-btn").classList.add("hidden");
  $("profile-install-btn").classList.add("hidden");
  showToast("KABRAZO installed on Home Screen!");
});

async function triggerInstallPrompt() {
  const prompt = state.deferredInstallPrompt;
  if (!prompt) {
    showToast("Open Chrome menu (⋮) → Add to Home screen");
    return;
  }
  prompt.prompt();
  const res = await prompt.userChoice;
  if (res?.outcome === "accepted") {
    $("install-banner").classList.add("hidden");
  }
  state.deferredInstallPrompt = null;
}

// --- Navigation ---
function switchTab(tab) {
  if (tab === "owner" && !state.isOwner) {
    showToast("Owner authorization required.");
    return;
  }
  state.currentTab = tab;
  ["home", "explore", "upload", "alerts", "profile", "owner"].forEach((name) => {
    const view = $(`tab-${name}`);
    if (!view) return;
    view.classList.toggle("hidden", name !== tab);
    view.classList.toggle("active", name === tab);
  });

  document.querySelectorAll("#bottom-nav .nav-item").forEach((btn) => {
    btn.classList.toggle("active", btn.dataset.tab === tab);
  });

  const topBar = $("top-bar");
  const titleEl = $("top-bar-title");
  if (tab === "home") {
    topBar.classList.add("overlay");
    titleEl.textContent = "KABRAZO";
  } else {
    topBar.classList.remove("overlay");
    const titles = {
      explore: "Explore",
      upload: "Create",
      alerts: "Alerts",
      profile: "Profile",
      owner: "Owner Control",
    };
    titleEl.textContent = titles[tab] || "KABRAZO";
    pauseAllFeedVideos();
  }

  if (tab === "home") {
    requestAnimationFrame(() => observeVisibleFeedVideo());
  } else if (tab === "explore") {
    renderExplore();
  } else if (tab === "upload") {
    renderUploadStepLog(buildAuthStepLog());
  } else if (tab === "alerts") {
    renderAlerts();
  } else if (tab === "profile") {
    renderProfile();
  } else if (tab === "owner") {
    renderOwnerPanel();
  }
}

// --- Auth & User/Profile Bootstrap ---
function buildDefaultUsername(email, uid) {
  const base = (email || "").split("@")[0].toLowerCase().replace(/[^a-z0-9_]/g, "_").slice(0, 22);
  const clean = base.length >= 3 ? base : `creator_${uid.slice(0, 6)}`;
  return clean;
}

async function ensureUserAndProfile(user) {
  const uid = user.uid;
  const email = (user.email || "").trim().toLowerCase();
  const isOwnerVerified = email === OWNER_EMAIL && user.emailVerified === true;
  const displayName = (user.displayName || email.split("@")[0] || "Creator").trim().slice(0, 60);
  const username = buildDefaultUsername(email, uid);

  const userRef = doc(db, "Users", uid);
  const userSnap = await getDoc(userRef);
  if (!userSnap.exists()) {
    await setDoc(userRef, {
      userId: uid,
      email: email.slice(0, 160),
      username,
      displayName,
      role: isOwnerVerified ? "owner" : "user",
      accountStatus: "active",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }

  const profRef = doc(db, "Profiles", uid);
  const profSnap = await getDoc(profRef);
  if (!profSnap.exists()) {
    const profilePayload = {
      userId: uid,
      username,
      displayName,
      bio: "",
      avatarUrl: (user.photoURL || "").slice(0, 500),
      languageCode: "en-IN",
      verified: isOwnerVerified,
      followersCount: 0,
      followingCount: 0,
      likesCount: 0,
      videosCount: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    await setDoc(profRef, profilePayload);
    state.profile = { id: uid, ...profilePayload };
  } else {
    state.profile = { id: uid, ...profSnap.data() };
  }
}

function clearSubscriptions() {
  state.unsubs.forEach((fn) => {
    try { fn(); } catch { /* ignore */ }
  });
  state.unsubs = [];
}

function startListeners(user) {
  clearSubscriptions();
  const uid = user.uid;

  // Public live videos (auto-approved + legacy pending videos awaiting migration)
  let fallbackSubscribed = false;
  state.unsubs.push(
    onSnapshot(
      query(collection(db, "Videos"), where("status", "in", ["approved", "pending"])),
      (snap) => {
        state.approvedVideos = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
        renderFeed();
        if (state.currentTab === "explore") renderExplore();
      },
      (err) => {
        console.warn("Live videos listener:", err?.message);
        if (err?.code === "permission-denied" && !fallbackSubscribed) {
          fallbackSubscribed = true;
          state.unsubs.push(
            onSnapshot(
              query(collection(db, "Videos"), where("status", "==", "approved")),
              (snap) => {
                state.approvedVideos = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
                renderFeed();
                if (state.currentTab === "explore") renderExplore();
              },
              (fbErr) => console.warn("Approved fallback listener:", fbErr?.message)
            )
          );
        }
      }
    )
  );

  // My videos (pending, approved, rejected)
  state.unsubs.push(
    onSnapshot(
      query(collection(db, "Videos"), where("userId", "==", uid)),
      (snap) => {
        state.myVideos = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
        renderFeed();
        if (state.currentTab === "profile") renderProfile();
      },
      (err) => console.warn("My videos listener:", err?.message)
    )
  );

  // Profiles directory for creator search
  state.unsubs.push(
    onSnapshot(
      collection(db, "Profiles"),
      (snap) => {
        state.profiles = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
        const me = state.profiles.find((p) => p.id === uid || p.userId === uid);
        if (me) state.profile = me;
        if (state.currentTab === "explore") renderExplore();
        if (state.currentTab === "profile") renderProfile();
        if (state.currentTab === "owner") renderOwnerPanel();
      },
      (err) => console.warn("Profiles listener:", err?.message)
    )
  );

  // My likes
  state.unsubs.push(
    onSnapshot(
      query(collection(db, "Likes"), where("userId", "==", uid)),
      (snap) => {
        state.myLikes = new Set(snap.docs.map((d) => d.data().videoId).filter(Boolean));
        updateFeedActionStates();
        if (state.currentTab === "profile") renderProfile();
      },
      (err) => console.warn("Likes listener:", err?.message)
    )
  );

  // My saves
  state.unsubs.push(
    onSnapshot(
      query(collection(db, "Saves"), where("userId", "==", uid)),
      (snap) => {
        state.mySaves = new Set(snap.docs.map((d) => d.data().videoId).filter(Boolean));
        updateFeedActionStates();
        if (state.currentTab === "profile") renderProfile();
      },
      (err) => console.warn("Saves listener:", err?.message)
    )
  );

  // My follows
  state.unsubs.push(
    onSnapshot(
      query(collection(db, "Follows"), where("followerId", "==", uid)),
      (snap) => {
        state.myFollows = new Set(snap.docs.map((d) => d.data().followingId).filter(Boolean));
        updateFeedActionStates();
        if (state.currentTab === "profile") renderProfile();
      },
      (err) => console.warn("Follows listener:", err?.message)
    )
  );

  // My notifications
  state.unsubs.push(
    onSnapshot(
      query(collection(db, "Notifications"), where("userId", "==", uid)),
      (snap) => {
        state.notifications = snap.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
        updateAlertsBadge();
        if (state.currentTab === "alerts") renderAlerts();
      },
      (err) => console.warn("Notifications listener:", err?.message)
    )
  );

  // Owner moderation queue + automatic migration of legacy pending videos to approved
  if (state.isOwner) {
    const autoMigratedIds = new Set();
    state.unsubs.push(
      onSnapshot(
        query(
          collection(db, "Videos"),
          where("status", "in", ["pending", "approved", "rejected", "removed", "hidden", "draft"])
        ),
        (snap) => {
          state.allVideosForOwner = snap.docs
            .map((d) => ({ id: d.id, ...d.data() }))
            .sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
          snap.docs.forEach((d) => {
            if (String(d.data()?.status || "").trim().toLowerCase() === "pending" && !autoMigratedIds.has(d.id)) {
              autoMigratedIds.add(d.id);
              updateDoc(doc(db, "Videos", d.id), {
                status: "approved",
                updatedAt: serverTimestamp(),
              }).catch((err) => console.warn("Auto-approve migration failed for", d.id, err?.message));
            }
          });
          if (state.currentTab === "owner") renderOwnerPanel();
        },
        (err) => console.warn("Owner videos listener:", err?.message)
      )
    );
  }
}

async function handleGoogleSignIn() {
  const btn = $("google-signin-btn");
  const label = $("google-signin-label");
  const errBox = $("auth-error-box");
  errBox.classList.add("hidden");
  btn.disabled = true;
  label.textContent = "Connecting to Google…";

  try {
    await signInWithPopup(auth, googleProvider);
  } catch (err) {
    const code = err?.code || "";
    if (
      code === "auth/popup-blocked" ||
      code === "auth/operation-not-supported-in-this-environment"
    ) {
      label.textContent = "Redirecting to Google…";
      await signInWithRedirect(auth, googleProvider);
      return;
    }
    errBox.textContent = err?.message || "Google sign-in failed. Please try again.";
    errBox.classList.remove("hidden");
    btn.disabled = false;
    label.textContent = "Sign in with Google";
  }
}

// Handle redirect sign-in result if returning from mobile Chrome redirect
getRedirectResult(auth).catch((err) => {
  if (err && err.code) {
    const errBox = $("auth-error-box");
    errBox.textContent = err.message || `Sign-in error (${err.code})`;
    errBox.classList.remove("hidden");
  }
});

onAuthStateChanged(auth, async (user) => {
  // Never disrupt an active upload with an auth listener redirect
  if (state.isUploading && user) {
    state.user = user;
    return;
  }

  $("splash-screen").classList.add("hidden");
  if (!user) {
    clearSubscriptions();
    state.user = null;
    state.profile = null;
    state.isOwner = false;
    $("main-app").classList.add("hidden");
    $("auth-screen").classList.remove("hidden");
    $("auth-shared-banner").classList.toggle("hidden", !state.pendingSharedVideoId);
    $("google-signin-btn").disabled = false;
    $("google-signin-label").textContent = "Sign in with Google";
    return;
  }

  state.user = user;
  state.isOwner =
    (user.email || "").toLowerCase() === OWNER_EMAIL && user.emailVerified === true;

  if (state.ownerMode && !state.isOwner) {
    showToast("This account is not the verified Owner account.");
  }

  $("top-owner-btn").classList.toggle("hidden", !state.isOwner);
  $("auth-screen").classList.add("hidden");
  $("main-app").classList.remove("hidden");

  try {
    await ensureUserAndProfile(user);
  } catch (err) {
    console.warn("Profile bootstrap warning:", err?.message);
    showToast(`Profile setup notice: ${err?.message || "check permissions"}`);
  }

  startListeners(user);
  const startTab = new URLSearchParams(window.location.search).get("tab");
  if (startTab && ["home", "explore", "upload", "alerts", "profile"].includes(startTab)) {
    switchTab(startTab);
  } else {
    switchTab(state.ownerMode && state.isOwner ? "owner" : "home");
  }
});

// --- HOME FEED ---
function pauseAllFeedVideos() {
  document.querySelectorAll("#feed-container video").forEach((v) => {
    try { v.pause(); } catch { /* ignore */ }
  });
}

function observeVisibleFeedVideo() {
  const container = $("feed-container");
  if (!container) return;
  if (state.feedObserver) state.feedObserver.disconnect();

  state.feedObserver = new IntersectionObserver(
    (entries) => {
      entries.forEach((entry) => {
        const video = entry.target.querySelector("video");
        const indicator = entry.target.querySelector(".feed-play-indicator");
        if (!video) return;
        if (entry.isIntersecting && entry.intersectionRatio >= 0.6 && state.currentTab === "home") {
          video.muted = !state.soundEnabled;
          video.play().then(() => {
            indicator?.classList.remove("visible");
          }).catch(() => {
            indicator?.classList.add("visible");
          });
        } else {
          video.pause();
        }
      });
    },
    { root: container, threshold: [0.6] }
  );

  container.querySelectorAll(".feed-item").forEach((el) => state.feedObserver.observe(el));
}

function renderFeed() {
  const container = $("feed-container");
  const videos = getAllFeedVideos();
  if (!videos.length) {
    container.innerHTML = `<div class="feed-empty"><h3>No videos yet</h3><p class="page-sub">Upload the first short video to KABRAZO.</p></div>`;
    return;
  }

  const uid = state.user?.uid || "";
  container.innerHTML = videos
    .map((v, idx) => {
      const videoSrc = v.secure_url || v.videoUrl || "";
      const hasRealVideo = /^https?:\/\//i.test(videoSrc);
      const poster = v.thumbnailUrl || resolvePoster(v.posterKey);
      const liked = state.myLikes.has(v.id);
      const saved = state.mySaves.has(v.id);
      const following = state.myFollows.has(v.userId);
      const isSelf = v.userId === uid;
      const musicLabel = v.songTitle
        ? `${v.songTitle}${v.singerName ? " · " + v.singerName : ""}`
        : "";
      const tags = Array.isArray(v.hashtags) ? v.hashtags.slice(0, 4).map((t) => `#${escapeHtml(t)}`).join(" ") : "";

      return `
        <article class="feed-item" data-video-id="${escapeHtml(v.id)}" data-index="${idx}">
          ${
            hasRealVideo
              ? `<video class="feed-video" src="${escapeHtml(videoSrc)}" poster="${escapeHtml(poster)}" playsinline webkit-playsinline preload="${idx === 0 ? "auto" : "metadata"}" ${state.autoScrollEnabled ? "" : "loop"} ${state.soundEnabled ? "" : "muted"}></video>`
              : `<img class="feed-poster" src="${escapeHtml(poster)}" alt="${escapeHtml(v.caption || "KABRAZO video")}" loading="${idx < 2 ? "eager" : "lazy"}" />`
          }
          <div class="feed-gradient-bottom"></div>
          ${
            hasRealVideo
              ? `<div class="feed-play-indicator"><svg viewBox="0 0 24 24" width="32" height="32" fill="currentColor"><path d="M8 5v14l11-7z"/></svg></div>`
              : ""
          }

          <div class="feed-overlay">
            <div class="creator-row">
              <span class="creator-name">@${escapeHtml(v.creatorUsername || v.creatorDisplayName || "creator")}</span>
              ${
                !isSelf && v.userId
                  ? `<button type="button" class="follow-pill ${following ? "following" : ""}" data-action="follow" data-uid="${escapeHtml(v.userId)}" data-username="${escapeHtml(v.creatorUsername || "creator")}">${following ? "Following" : "Follow"}</button>`
                  : ""
              }
            </div>
            <p class="feed-caption">${escapeHtml(v.caption || "")} ${tags}</p>
            <div class="feed-meta-row">
              <span class="meta-pill">${escapeHtml(v.category || "General")}</span>
              <span class="meta-pill">${escapeHtml(v.languageCode || "en-IN")}</span>
              ${!hasRealVideo ? `<span class="meta-pill">Preview Card</span>` : ""}
            </div>
            ${
              musicLabel
                ? `<button type="button" class="music-pill" data-action="preview-music" data-url="${escapeHtml(v.musicPreviewUrl || "")}">
                    <span>♪</span><span>${escapeHtml(musicLabel)}</span>
                  </button>`
                : ""
            }
          </div>

          <div class="feed-rail">
            <button type="button" class="rail-pill-btn ${state.autoScrollEnabled ? "active" : ""}" data-action="toggle-autoscroll" aria-label="Auto-scroll">
              <svg viewBox="0 0 24 24" width="18" height="18" fill="currentColor"><path d="M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z"/></svg>
              <span>${state.autoScrollEnabled ? "ON" : "OFF"}</span>
            </button>

            <button type="button" class="rail-pill-btn ${state.soundEnabled ? "active" : ""}" data-action="toggle-sound" aria-label="Toggle sound">
              ${
                state.soundEnabled
                  ? `<svg viewBox="0 0 24 24" width="18" height="18" fill="currentColor"><path d="M3 9v6h4l5 5V4L7 9H3zm13.5 3A4.5 4.5 0 0 0 14 7.97v8.05c1.48-.73 2.5-2.25 2.5-4.02z"/></svg><span>UNMUTE</span>`
                  : `<svg viewBox="0 0 24 24" width="18" height="18" fill="currentColor"><path d="M16.5 12A4.5 4.5 0 0 0 14 7.97v2.21l2.45 2.45c.03-.2.05-.41.05-.63zm2.5 0c0 .94-.2 1.82-.54 2.64l1.51 1.51A8.8 8.8 0 0 0 21 12c0-4.28-2.99-7.86-7-8.77v2.06c2.89.86 5 3.54 5 6.71zM4.27 3 3 4.27 7.73 9H3v6h4l5 5v-6.73l4.25 4.25c-.67.52-1.42.93-2.25 1.18v2.06a8.99 8.99 0 0 0 3.69-1.81L19.73 21 21 19.73l-9-9L4.27 3zM12 4 9.91 6.09 12 8.18V4z"/></svg><span>MUTE</span>`
              }
            </button>

            <button type="button" class="rail-action-btn ${liked ? "liked" : ""}" data-action="like" data-id="${escapeHtml(v.id)}" aria-label="Like video">
              <svg viewBox="0 0 24 24" width="24" height="24" fill="currentColor"><path d="M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z"/></svg>
              <span>${formatCount(Math.max(liked ? 1 : 0, Number(v.likesCount) || 0))}</span>
            </button>

            <button type="button" class="rail-action-btn" data-action="comment" data-id="${escapeHtml(v.id)}" aria-label="Comments">
              <svg viewBox="0 0 24 24" width="24" height="24" fill="currentColor"><path d="M21 6h-2v9H6v2a1 1 0 0 0 1 1h11l4 4V7a1 1 0 0 0-1-1zm-4 6V3a1 1 0 0 0-1-1H3a1 1 0 0 0-1 1v14l4-4h10a1 1 0 0 0 1-1z"/></svg>
              <span>${formatCount(Math.max(0, Number(v.commentsCount) || 0))}</span>
            </button>

            <button type="button" class="rail-action-btn ${saved ? "saved" : ""}" data-action="save" data-id="${escapeHtml(v.id)}" aria-label="Save video">
              <svg viewBox="0 0 24 24" width="24" height="24" fill="currentColor"><path d="M17 3H7a2 2 0 0 0-2 2v16l7-3 7 3V5a2 2 0 0 0-2-2z"/></svg>
              <span>${formatCount(v.savesCount || 0)}</span>
            </button>

            <button type="button" class="rail-action-btn" data-action="share" data-id="${escapeHtml(v.id)}" data-creator="${escapeHtml(v.creatorUsername || "creator")}" aria-label="Share video">
              <svg viewBox="0 0 24 24" width="24" height="24" fill="currentColor"><path d="M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81A3 3 0 0 0 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65a2.92 2.92 0 1 0 2.92-2.92z"/></svg>
              <span>${formatCount(v.sharesCount || 0)}</span>
            </button>

            ${
              v.downloadAllowed && hasRealVideo
                ? `<a class="rail-action-btn" href="${escapeHtml(videoSrc)}" download="kabrazo_${escapeHtml(v.id)}.mp4" target="_blank" rel="noopener" aria-label="Download video" style="text-decoration:none">
                    <svg viewBox="0 0 24 24" width="22" height="22" fill="currentColor"><path d="M5 20h14v-2H5v2zM19 9h-4V3H9v6H5l7 7 7-7z"/></svg>
                    <span>Save</span>
                  </a>`
                : ""
            }
          </div>
        </article>
      `;
    })
    .join("");

  // Tap video to play/pause & handle auto-scroll on ended
  container.querySelectorAll(".feed-item").forEach((item) => {
    const video = item.querySelector("video");
    const indicator = item.querySelector(".feed-play-indicator");
    if (!video) return;
    video.addEventListener("click", () => {
      if (video.paused) {
        video.play().catch(() => {});
        indicator?.classList.remove("visible");
      } else {
        video.pause();
        indicator?.classList.add("visible");
      }
    });
    video.addEventListener("loadedmetadata", () => {
      const vw = video.videoWidth;
      const vh = video.videoHeight;
      const rect = video.getBoundingClientRect();
      if (vw > 0 && vh > 0 && rect.width > 0 && rect.height > 0) {
        const vRatio = vw / vh;
        const cRatio = rect.width / rect.height;
        const cropFactor = Math.max(vRatio / cRatio, cRatio / vRatio);
        video.style.objectFit = cropFactor <= 1.85 ? "cover" : "contain";
      }
    });
    video.addEventListener("ended", () => {
      if (state.autoScrollEnabled) {
        const next = item.nextElementSibling;
        if (next) next.scrollIntoView({ behavior: "smooth" });
      }
    });
  });

  if (state.currentTab === "home") {
    observeVisibleFeedVideo();
  }
}

function updateFeedActionStates() {
  document.querySelectorAll("#feed-container .feed-item").forEach((el) => {
    const vid = el.dataset.videoId;
    el.querySelector('[data-action="like"]')?.classList.toggle("liked", state.myLikes.has(vid));
    el.querySelector('[data-action="save"]')?.classList.toggle("saved", state.mySaves.has(vid));
    const followBtn = el.querySelector('[data-action="follow"]');
    if (followBtn) {
      const following = state.myFollows.has(followBtn.dataset.uid);
      followBtn.classList.toggle("following", following);
      followBtn.textContent = following ? "Following" : "Follow";
    }
  });
}

function updateSoundAndAutoScrollButtons() {
  document.querySelectorAll('[data-action="toggle-sound"]').forEach((btn) => {
    btn.classList.toggle("active", state.soundEnabled);
    btn.querySelector("span").textContent = state.soundEnabled ? "UNMUTE" : "MUTE";
  });
  document.querySelectorAll('[data-action="toggle-autoscroll"]').forEach((btn) => {
    btn.classList.toggle("active", state.autoScrollEnabled);
    btn.querySelector("span").textContent = state.autoScrollEnabled ? "ON" : "OFF";
  });
  document.querySelectorAll("#feed-container video").forEach((v) => {
    v.muted = !state.soundEnabled;
    v.loop = !state.autoScrollEnabled;
  });
}

// Feed delegated click handler
$("feed-container").addEventListener("click", async (e) => {
  const btn = e.target.closest("[data-action]");
  if (!btn) return;
  const action = btn.dataset.action;

  if (action === "toggle-sound") {
    state.soundEnabled = !state.soundEnabled;
    updateSoundAndAutoScrollButtons();
    showToast(state.soundEnabled ? "Sound ON" : "Muted");
    return;
  }

  if (action === "toggle-autoscroll") {
    state.autoScrollEnabled = !state.autoScrollEnabled;
    updateSoundAndAutoScrollButtons();
    showToast(state.autoScrollEnabled ? "Auto-scroll ON" : "Auto-scroll OFF");
    return;
  }

  if (action === "preview-music") {
    const url = btn.dataset.url;
    if (!url) {
      showToast("No audio preview URL attached.");
      return;
    }
    toggleAudioPreview(url);
    return;
  }

  if (!state.user) {
    showToast("Login first");
    return;
  }

  const uid = state.user.uid;
  const videoId = btn.dataset.id;

  if (action === "like") {
    const liked = state.myLikes.has(videoId);
    const ref = doc(db, "Likes", safeId(`${videoId}_${uid}`));
    try {
      if (liked) await deleteDoc(ref);
      else await setDoc(ref, { videoId, userId: uid, createdAt: serverTimestamp() });
      if (!videoId.startsWith("preview_")) {
        try {
          await updateDoc(doc(db, "Videos", videoId), {
            likesCount: increment(liked ? -1 : 1),
            updatedAt: serverTimestamp(),
          });
        } catch (counterErr) {
          // Roll back Likes doc so heart & likesCount stay consistent
          if (liked) await setDoc(ref, { videoId, userId: uid, createdAt: serverTimestamp() }).catch(() => {});
          else await deleteDoc(ref).catch(() => {});
          throw counterErr;
        }
      }
    } catch (err) {
      showToast(err?.message || "Could not update like.");
    }
    return;
  }

  if (action === "save") {
    const saved = state.mySaves.has(videoId);
    const ref = doc(db, "Saves", safeId(`${videoId}_${uid}`));
    try {
      if (saved) await deleteDoc(ref);
      else await setDoc(ref, { videoId, userId: uid, createdAt: serverTimestamp() });
      if (!videoId.startsWith("preview_")) {
        await updateDoc(doc(db, "Videos", videoId), {
          savesCount: increment(saved ? -1 : 1),
          updatedAt: serverTimestamp(),
        });
      }
      showToast(saved ? "Removed from Saved" : "Saved!");
    } catch (err) {
      showToast(err?.message || "Could not save video.");
    }
    return;
  }

  if (action === "follow") {
    const targetUid = btn.dataset.uid;
    const targetUsername = btn.dataset.username || "creator";
    if (targetUid === uid) return;
    const following = state.myFollows.has(targetUid);
    const ref = doc(db, "Follows", safeId(`${uid}_${targetUid}`));
    try {
      if (following) {
        await deleteDoc(ref);
      } else {
        await setDoc(ref, {
          followerId: uid,
          followingId: targetUid,
          followingUsername: targetUsername.slice(0, 40),
          createdAt: serverTimestamp(),
        });
      }
      showToast(following ? `Unfollowed @${targetUsername}` : `Following @${targetUsername}`);
    } catch (err) {
      showToast(err?.message || "Could not update follow.");
    }
    return;
  }

  if (action === "comment") {
    openCommentsSheet(videoId);
    return;
  }

  if (action === "share") {
    const creator = btn.dataset.creator || "creator";
    const url = `https://namasudrakaruna91-oss.github.io/india-tiktok-app/watch.html?v=${encodeURIComponent(videoId)}`;
    const text = `Watch @${creator}'s video on KABRAZO: ${url}`;
    try {
      if (navigator.share) {
        await navigator.share({ title: "KABRAZO", text, url });
      } else {
        await navigator.clipboard.writeText(text);
        showToast("Share link copied!");
      }
      if (!videoId.startsWith("preview_")) {
        await updateDoc(doc(db, "Videos", videoId), {
          sharesCount: increment(1),
          updatedAt: serverTimestamp(),
        });
      }
    } catch {
      // User cancelled share dialog
    }
  }
});

// --- Audio Preview (iTunes previewUrl) ---
function toggleAudioPreview(url) {
  const audio = $("music-preview-audio");
  if (!url) return;
  if (state.playingPreviewUrl === url && !audio.paused) {
    audio.pause();
    state.playingPreviewUrl = "";
    showToast("Preview paused");
    return;
  }
  audio.src = url;
  state.playingPreviewUrl = url;
  audio.play().then(() => showToast("Playing preview…")).catch(() => {
    showToast("Tap again to play audio preview");
  });
}

// --- Comments Bottom Sheet ---
function openCommentsSheet(videoId) {
  state.activeCommentsVideoId = videoId;
  $("comments-sheet").classList.remove("hidden");
  $("comments-list").innerHTML = `<div class="empty-state">Loading comments…</div>`;
  if (state.commentsUnsub) state.commentsUnsub();

  state.commentsUnsub = onSnapshot(
    query(collection(db, "Comments"), where("videoId", "==", videoId)),
    (snap) => {
      const items = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
      $("comments-title").textContent = `Comments (${items.length})`;
      if (!items.length) {
        $("comments-list").innerHTML = `<div class="empty-state">Be the first to comment!</div>`;
        return;
      }
      $("comments-list").innerHTML = items
        .map(
          (c) => `
          <div class="comment-item">
            <div class="comment-author">@${escapeHtml(c.username || "creator")}</div>
            <div class="comment-body">${escapeHtml(c.body || "")}</div>
          </div>`
        )
        .join("");
    },
    (err) => {
      $("comments-list").innerHTML = `<div class="empty-state">${escapeHtml(err?.message || "Failed to load comments.")}</div>`;
    }
  );
}

function closeCommentsSheet() {
  $("comments-sheet").classList.add("hidden");
  state.activeCommentsVideoId = null;
  if (state.commentsUnsub) {
    state.commentsUnsub();
    state.commentsUnsub = null;
  }
}

$("comments-close-btn").addEventListener("click", closeCommentsSheet);
$("comment-form").addEventListener("submit", async (e) => {
  e.preventDefault();
  const input = $("comment-input");
  const body = input.value.trim();
  const videoId = state.activeCommentsVideoId;
  if (!body || !videoId || !state.user) return;
  try {
    const newRef = doc(collection(db, "Comments"));
    await setDoc(newRef, {
      videoId,
      userId: state.user.uid,
      username: (state.profile?.username || "creator").slice(0, 40),
      displayName: (state.profile?.displayName || "Creator").slice(0, 60),
      body: body.slice(0, 500),
      likesCount: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    if (!videoId.startsWith("preview_")) {
      await updateDoc(doc(db, "Videos", videoId), {
        commentsCount: increment(1),
        updatedAt: serverTimestamp(),
      });
    }
    input.value = "";
  } catch (err) {
    showToast(err?.message || "Could not post comment.");
  }
});

// --- EXPLORE & ONLINE ITUNES SEARCH ---
function populateSelects() {
  const exploreLang = $("explore-language-select");
  exploreLang.innerHTML =
    `<option value="all">All 41 Languages</option>` +
    LANGUAGES.map((l) => `<option value="${l.code}">${escapeHtml(l.name)} — ${escapeHtml(l.native)}</option>`).join("");

  const uploadLang = $("upload-language-select");
  uploadLang.innerHTML = LANGUAGES.map(
    (l) => `<option value="${l.code}">${escapeHtml(l.name)} (${l.code})</option>`
  ).join("");
  uploadLang.value = "en-IN";

  const uploadCat = $("upload-category-select");
  uploadCat.innerHTML = CATEGORIES.map((c) => `<option value="${escapeHtml(c)}">${escapeHtml(c)}</option>`).join("");

  const catChips = $("explore-category-chips");
  catChips.innerHTML = ["All", ...CATEGORIES]
    .map(
      (c) => `<button type="button" class="chip ${c === state.exploreCategory ? "active" : ""}" data-cat="${escapeHtml(c)}">${escapeHtml(c)}</button>`
    )
    .join("");
}

function renderExplore() {
  const target = $("explore-results");
  const q = state.exploreQuery.trim().toLowerCase();
  const lang = state.exploreLanguage;
  const cat = state.exploreCategory;

  if (state.exploreTab === "music") {
    const queryTerm = state.exploreQuery.trim() || "Hindi songs";
    searchItunesOnline(queryTerm, target, false);
    return;
  }

  if (state.exploreTab === "creators") {
    const list = state.profiles.filter((p) => {
      if (lang !== "all" && (p.languageCode || "").toLowerCase() !== lang.toLowerCase()) return false;
      if (!q) return true;
      return (
        (p.displayName || "").toLowerCase().includes(q) ||
        (p.username || "").toLowerCase().includes(q) ||
        (p.bio || "").toLowerCase().includes(q)
      );
    });
    if (!list.length) {
      target.innerHTML = `<div class="empty-state">No matching creators found.</div>`;
      return;
    }
    target.innerHTML = list
      .map((p) => {
        const following = state.myFollows.has(p.userId || p.id);
        return `
          <div class="card creator-card">
            <div class="creator-card-left">
              <img class="creator-card-avatar" src="${escapeHtml(p.avatarUrl || "./assets/icon-192.png")}" alt="" />
              <div>
                <div class="creator-card-name">${escapeHtml(p.displayName || p.username || "Creator")}</div>
                <div class="creator-card-sub">@${escapeHtml(p.username || "creator")} · ${escapeHtml(p.languageCode || "en-IN")}</div>
              </div>
            </div>
            ${
              (p.userId || p.id) !== state.user?.uid
                ? `<button type="button" class="follow-pill ${following ? "following" : ""}" data-explore-follow="${escapeHtml(p.userId || p.id)}" data-username="${escapeHtml(p.username || "creator")}">${following ? "Following" : "Follow"}</button>`
                : ""
            }
          </div>`;
      })
      .join("");
    return;
  }

  // Videos tab: case-insensitive partial search across caption, hashtag, category, creator, language
  const videos = getAllFeedVideos().filter((v) => {
    if (lang !== "all" && (v.languageCode || "").toLowerCase() !== lang.toLowerCase()) return false;
    if (cat !== "All" && (v.category || "").toLowerCase() !== cat.toLowerCase()) return false;
    if (!q) return true;
    const tags = Array.isArray(v.hashtags) ? v.hashtags.join(" ") : "";
    const hay = `${v.caption || ""} ${tags} ${v.category || ""} ${v.creatorUsername || ""} ${v.creatorDisplayName || ""} ${v.songTitle || ""} ${v.singerName || ""}`.toLowerCase();
    return hay.includes(q);
  });

  if (!videos.length) {
    target.innerHTML = `<div class="empty-state">No videos match this search or language filter.</div>`;
    return;
  }

  target.innerHTML = `<div class="video-grid">${videos
    .map(
      (v) => `
      <div class="video-tile" data-open-video="${escapeHtml(v.id)}">
        <img src="${escapeHtml(v.thumbnailUrl || resolvePoster(v.posterKey))}" alt="${escapeHtml(v.caption || "")}" loading="lazy" />
        <div class="video-tile-overlay">
          <div class="video-tile-caption">${escapeHtml(v.caption || "")}</div>
          <div class="video-tile-meta">@${escapeHtml(v.creatorUsername || "creator")} · ${escapeHtml(v.languageCode || "en-IN")}</div>
        </div>
      </div>`
    )
    .join("")}</div>`;
}

let itunesTimer = null;
async function searchItunesOnline(term, container, forPicker) {
  const clean = (term || "").trim();
  if (!clean) {
    container.innerHTML = `<div class="empty-state">Type a song, singer, or language (e.g. Zubeen Garg, Assamese song, Hindi songs).</div>`;
    return;
  }
  container.innerHTML = `<div class="empty-state">Searching iTunes online…</div>`;
  try {
    const url = `${ITUNES_SEARCH_URL}?term=${encodeURIComponent(clean)}&media=music&entity=song&limit=25`;
    const res = await fetch(url);
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const data = await res.json();
    const results = Array.isArray(data?.results) ? data.results : [];
    if (!results.length) {
      container.innerHTML = `<div class="empty-state">No results found for "${escapeHtml(clean)}".</div>`;
      return;
    }
    container.innerHTML = results
      .map((t) => {
        const trackJson = escapeHtml(
          JSON.stringify({
            id: `itunes_${t.trackId}`,
            title: t.trackName || "Untitled",
            artist: t.artistName || "Unknown",
            coverUrl: t.artworkUrl100 || "",
            previewUrl: t.previewUrl || "",
          })
        );
        return `
          <div class="music-row">
            <img class="music-cover" src="${escapeHtml(t.artworkUrl100 || "./assets/icon-192.png")}" alt="" loading="lazy" />
            <div class="music-meta">
              <div class="music-title">${escapeHtml(t.trackName || "Untitled")}</div>
              <div class="music-artist">${escapeHtml(t.artistName || "Unknown")}</div>
            </div>
            ${
              t.previewUrl
                ? `<button type="button" class="btn btn-outline btn-xs" data-play-url="${escapeHtml(t.previewUrl)}">Play</button>`
                : ""
            }
            ${
              forPicker
                ? `<button type="button" class="btn btn-primary btn-xs" data-pick-track='${trackJson}'>Use</button>`
                : ""
            }
          </div>`;
      })
      .join("");
  } catch (err) {
    container.innerHTML = `<div class="error-box">Network error searching iTunes: ${escapeHtml(err?.message || "Check connection.")}</div>`;
  }
}

// --- UPLOAD FLOW (5-step log, 500 MB Cloudinary chunked, retry, never navigates Home on failure) ---
function buildAuthStepLog() {
  const uid = state.user?.uid || "";
  return [
    { n: 1, title: "User logged in?", status: uid ? "pass" : "fail", detail: uid ? `UID: ${uid}` : "NOT LOGGED IN" },
    { n: 2, title: "Video file read?", status: state.pickedVideoFile ? "pass" : "pending", detail: state.pickedVideoFile ? `${formatBytes(state.pickedVideoFile.size)} · ${state.pickedVideoFile.type || "video/mp4"}` : "Waiting…" },
    { n: 3, title: "Cloudinary upload started?", status: "pending", detail: "Waiting…" },
    { n: 4, title: "Upload progress %", status: "pending", detail: "0%" },
    { n: 5, title: "Firestore document created?", status: "pending", detail: "Waiting…" },
  ];
}

function renderUploadStepLog(steps, summaryLabel = "Ready") {
  $("upload-step-summary").textContent = summaryLabel;
  $("upload-step-list").innerHTML = steps
    .map(
      (s) => `
      <div class="step-row">
        <div class="step-dot ${s.status}">${s.status === "pass" ? "✓" : s.status === "fail" ? "!" : s.n}</div>
        <div>
          <div class="step-title">Step ${s.n}: ${escapeHtml(s.title)}</div>
          <div class="step-detail">${escapeHtml(s.detail)}</div>
        </div>
      </div>`
    )
    .join("");
}

function handlePickedVideo(file) {
  const infoEl = $("picked-file-info");
  const errEl = $("picked-file-error");
  infoEl.classList.add("hidden");
  errEl.classList.add("hidden");
  $("upload-error-banner").classList.add("hidden");
  $("upload-success-banner").classList.add("hidden");

  if (!file) {
    state.pickedVideoFile = null;
    renderUploadStepLog(buildAuthStepLog());
    return;
  }

  const check = validateVideoFile(file);
  if (!check.ok) {
    state.pickedVideoFile = null;
    errEl.textContent = check.message;
    errEl.classList.remove("hidden");
    showToast(check.message);
    renderUploadStepLog(buildAuthStepLog());
    return;
  }

  state.pickedVideoFile = file;
  infoEl.textContent = `Selected: ${file.name} · ${formatBytes(file.size)} · ${file.type || "video/mp4"}`;
  infoEl.classList.remove("hidden");
  renderUploadStepLog(buildAuthStepLog());
}

async function handleSubmitVideo() {
  if (state.isUploading) return;
  const steps = buildAuthStepLog();
  const errBanner = $("upload-error-banner");
  const okBanner = $("upload-success-banner");
  const progressCard = $("upload-progress-card");
  errBanner.classList.add("hidden");
  okBanner.classList.add("hidden");

  function failAt(stepNum, code, message) {
    steps[stepNum - 1].status = "fail";
    steps[stepNum - 1].detail = message;
    renderUploadStepLog(steps, `Step ${stepNum} Failed`);
    saveLastUploadLog({
      stepNumber: stepNum,
      stepTitle: steps[stepNum - 1].title,
      status: "FAIL",
      detail: message,
      errorCode: code,
      errorMessage: message,
    });
    $("upload-error-title").textContent = `Step ${stepNum} Failed — Stayed on Upload Screen`;
    $("upload-error-code").textContent = `Error Code: ${code}`;
    $("upload-error-msg").textContent = message;
    errBanner.classList.remove("hidden");
    progressCard.classList.add("hidden");
    $("submit-video-btn").disabled = false;
    state.isUploading = false;
  }

  // Step 1: Login check
  if (!state.user || !state.user.uid) {
    failAt(1, "ERROR_NOT_AUTHENTICATED", "Login first");
    return;
  }
  const uid = state.user.uid;
  saveLastUploadLog({ stepNumber: 1, stepTitle: "User logged in?", status: "PASS", detail: `UID: ${uid}` });

  // Step 2: File & caption check
  const file = state.pickedVideoFile;
  const fileCheck = validateVideoFile(file);
  if (!fileCheck.ok) {
    failAt(2, fileCheck.code, fileCheck.message);
    return;
  }
  const caption = $("upload-caption-input").value.trim().slice(0, 500);
  if (!caption) {
    failAt(2, "CAPTION_REQUIRED", "Caption is required before submitting.");
    return;
  }
  steps[1].status = "pass";
  steps[1].detail = `${formatBytes(file.size)} · ${file.type || "video/mp4"}`;
  renderUploadStepLog(steps, "Uploading…");
  saveLastUploadLog({ stepNumber: 2, stepTitle: "Video file read?", status: "PASS", detail: steps[1].detail });

  state.isUploading = true;
  $("submit-video-btn").disabled = true;
  progressCard.classList.remove("hidden");
  $("upload-progress-pct").textContent = "0%";
  $("upload-progress-bar").style.width = "0%";
  $("upload-progress-stage").textContent = "Starting Cloudinary upload…";
  $("upload-progress-bytes").textContent = formatBytesProgress(0, file.size);

  let receivedBytes = false;
  let lastDiskPct = -1;
  let cloudResult = null;

  // Step 3 & 4: Cloudinary unsigned chunked upload (6 MB chunks, retry, real progress)
  try {
    steps[2].status = "running";
    steps[2].detail = "Connecting to Cloudinary…";
    steps[3].status = "running";
    steps[3].detail = "0%";
    renderUploadStepLog(steps, "Uploading…");

    cloudResult = await uploadVideoToCloudinary(file, {
      onBeforeStart: (info) => {
        steps[2].detail = info;
        renderUploadStepLog(steps, "Uploading…");
        saveLastUploadLog({ stepNumber: 3, stepTitle: "Cloudinary upload started?", status: "RUNNING", detail: info });
      },
      onProgress: (fraction, sent, total) => {
        const pct = Math.min(100, Math.max(0, Math.round(fraction * 100)));
        if (sent > 0 && !receivedBytes) {
          receivedBytes = true;
          steps[2].status = "pass";
          steps[2].detail = "Cloudinary: qjgj6a3a (india_tiktok_upload)";
        }
        steps[3].status = "running";
        steps[3].detail = `${pct}% (${formatBytesProgress(sent, total)})`;
        $("upload-progress-pct").textContent = `${pct}%`;
        $("upload-progress-bar").style.width = `${pct}%`;
        $("upload-progress-stage").textContent = `Uploading to Cloudinary… ${pct}%`;
        $("upload-progress-bytes").textContent = formatBytesProgress(sent, total);
        if (pct % 10 === 0 && pct !== lastDiskPct) {
          lastDiskPct = pct;
          saveLastUploadLog({ stepNumber: 4, stepTitle: "Upload progress %", status: "RUNNING", detail: steps[3].detail });
          renderUploadStepLog(steps, `${pct}%`);
        }
      },
    });

    steps[2].status = "pass";
    steps[2].detail = `public_id: ${cloudResult.public_id}`;
    steps[3].status = "pass";
    steps[3].detail = `100% (${formatBytes(cloudResult.bytes)})`;
    renderUploadStepLog(steps, "Saving to Firestore…");
  } catch (err) {
    const failStep = receivedBytes ? 4 : 3;
    const code = err?.code || "CLOUDINARY_UPLOAD_ERROR";
    failAt(failStep, code, err?.message || "Cloudinary upload failed. Tap Retry to try again.");
    return;
  }

  // Step 5: Save video metadata + secure_url + public_id in Firestore Videos collection
  try {
    const docRef = doc(collection(db, "Videos"));
    steps[4].status = "running";
    steps[4].detail = `Creating Videos/${docRef.id}…`;
    $("upload-progress-stage").textContent = "Saving video details to Firestore…";
    renderUploadStepLog(steps, "Saving…");
    saveLastUploadLog({ stepNumber: 5, stepTitle: "Firestore document created?", status: "RUNNING", detail: steps[4].detail });

    const tags = $("upload-hashtags-input").value
      .split(/[\s,#]+/)
      .map((t) => t.trim().toLowerCase().slice(0, 32))
      .filter(Boolean)
      .filter((t, i, arr) => arr.indexOf(t) === i)
      .slice(0, 10);

    let savedStatus = "approved";
    const payload = {
      userId: uid,
      creatorUsername: (state.profile?.username || "creator").slice(0, 40),
      creatorDisplayName: (state.profile?.displayName || "Creator").slice(0, 60),
      caption,
      videoUrl: cloudResult.secure_url.slice(0, 1000),
      secure_url: cloudResult.secure_url.slice(0, 1000),
      public_id: cloudResult.public_id.slice(0, 500),
      storagePath: cloudResult.public_id.slice(0, 500),
      storageSynced: true,
      mediaType: "video",
      posterKey: state.selectedPoster,
      languageCode: $("upload-language-select").value || "en-IN",
      category: $("upload-category-select").value || "General",
      hashtags: tags,
      status: savedStatus,
      downloadAllowed: $("upload-download-toggle").checked,
      durationSec: Math.min(UPLOAD_LIMITS.maxVideoDurationSec, Math.round(cloudResult.durationSec || 0)),
      viewsCount: 0,
      likesCount: 0,
      commentsCount: 0,
      savesCount: 0,
      sharesCount: 0,
      licenseVerified: true,
      frameHashes: [],
      audioHash: "",
      copyrightStatus: "clear",
      copyrightClaimId: "",
      copyrightOriginalVideoId: "",
      copyrightOriginalUserId: "",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };

    if (state.selectedMusic) {
      payload.musicId = String(state.selectedMusic.id || "").slice(0, 128);
      payload.songTitle = String(state.selectedMusic.title || "").slice(0, 120);
      payload.singerName = String(state.selectedMusic.artist || "").slice(0, 100);
      if (state.selectedMusic.previewUrl) {
        payload.musicPreviewUrl = String(state.selectedMusic.previewUrl).slice(0, 1000);
      }
    }

    try {
      await setDoc(docRef, payload);
    } catch (writeErr) {
      if (writeErr?.code === "permission-denied" && !state.isOwner) {
        savedStatus = "pending";
        await setDoc(docRef, { ...payload, status: "pending" });
      } else {
        throw writeErr;
      }
    }

    const localCreated = {
      ...payload,
      status: savedStatus,
      id: docRef.id,
      createdAt: { seconds: Math.floor(Date.now() / 1000) },
      createdAtMs: Date.now(),
    };
    state.myVideos = [localCreated, ...(state.myVideos || []).filter((v) => v.id !== docRef.id)];
    state.approvedVideos = [localCreated, ...(state.approvedVideos || []).filter((v) => v.id !== docRef.id)];
    renderFeed();
    if (state.currentTab === "profile") renderProfile();

    const statusLabel = savedStatus === "approved" ? "AUTO-APPROVED (LIVE)" : "pending";
    steps[4].status = "pass";
    steps[4].detail = `Document ID: ${docRef.id} · ${statusLabel}`;
    renderUploadStepLog(steps, "Complete");
    saveLastUploadLog({
      stepNumber: 5,
      stepTitle: "Firestore document created?",
      status: "PASS",
      detail: `Document ID: ${docRef.id} · ${statusLabel} · public_id=${cloudResult.public_id}`,
    });

    $("upload-progress-pct").textContent = "100%";
    $("upload-progress-bar").style.width = "100%";
    $("upload-progress-stage").textContent = `Upload complete · ID: ${docRef.id}`;
    $("upload-success-msg").textContent =
      `Document ID: ${docRef.id}. Uploaded & live on Home immediately for everyone.`;
    okBanner.classList.remove("hidden");
    showToast("Uploaded & live on Home!");
  } catch (err) {
    failAt(5, err?.code || "FIRESTORE_ERROR", err?.message || "Failed to save video document in Firestore.");
    return;
  } finally {
    state.isUploading = false;
    $("submit-video-btn").disabled = false;
  }
}

// --- ALERTS ---
function updateAlertsBadge() {
  const unread = state.notifications.filter((n) => !n.read).length;
  const dot = $("nav-alerts-dot");
  const badge = $("alerts-count-badge");
  dot.textContent = String(unread);
  dot.classList.toggle("hidden", unread === 0);
  badge.textContent = `${unread} unread`;
  badge.classList.toggle("hidden", unread === 0);
}

function renderAlerts() {
  const list = $("alerts-list");
  if (!state.notifications.length) {
    list.innerHTML = `<div class="empty-state">No alerts yet.</div>`;
    return;
  }
  list.innerHTML = state.notifications
    .map(
      (n) => `
      <div class="card alert-card ${n.read ? "" : "unread"}" data-alert-id="${escapeHtml(n.id)}">
        <div class="card-title-row">
          <span class="card-title">${escapeHtml(n.title || "Notification")}</span>
          <span class="badge ${n.read ? "badge-muted" : "badge-crimson"}">${n.read ? "Read" : "New"}</span>
        </div>
        <p class="page-sub" style="margin-top:6px">${escapeHtml(n.message || "")}</p>
      </div>`
    )
    .join("");
}

// --- PROFILE ---
function renderProfile() {
  const p = state.profile || {};
  $("profile-display-name").textContent = p.displayName || state.user?.displayName || "Creator";
  $("profile-username").textContent = `@${p.username || "creator"}`;
  $("profile-email").textContent = state.user?.email || "";
  $("profile-bio").textContent = p.bio || "No bio yet. Tap Edit Profile to add one.";
  $("profile-avatar-img").src = p.avatarUrl || state.user?.photoURL || "./assets/icon-192.png";

  $("stat-videos").textContent = formatCount(state.myVideos.length);
  $("stat-followers").textContent = formatCount(p.followersCount || 0);
  $("stat-following").textContent = formatCount(state.myFollows.size);
  $("stat-likes").textContent = formatCount(p.likesCount || 0);

  const lastLog = getLastUploadLog();
  const logCard = $("profile-last-upload-card");
  if (lastLog) {
    logCard.classList.remove("hidden");
    $("profile-last-upload-body").textContent =
      `Step ${lastLog.stepNumber} (${lastLog.status}): ${lastLog.stepTitle}\n` +
      `${lastLog.detail}` +
      (lastLog.errorCode ? `\nCode: ${lastLog.errorCode}` : "") +
      (lastLog.errorMessage ? `\nError: ${lastLog.errorMessage}` : "");
  } else {
    logCard.classList.add("hidden");
  }

  let items = [];
  if (state.profileTab === "videos") {
    items = [...state.myVideos].sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
  } else if (state.profileTab === "saved") {
    items = getAllFeedVideos().filter((v) => state.mySaves.has(v.id));
  } else {
    items = getAllFeedVideos().filter((v) => state.myLikes.has(v.id));
  }

  const grid = $("profile-video-grid");
  if (!items.length) {
    grid.innerHTML = `<div class="empty-state" style="grid-column:1/-1">No videos here yet.</div>`;
    return;
  }
  grid.innerHTML = items
    .map((v) => {
      const badgeClass =
        v.status === "approved" ? "badge-green" : v.status === "rejected" ? "badge-crimson" : "badge-amber";
      return `
        <div class="video-tile" data-open-video="${escapeHtml(v.id)}">
          <img src="${escapeHtml(v.thumbnailUrl || resolvePoster(v.posterKey))}" alt="" loading="lazy" />
          ${
            state.profileTab === "videos"
              ? `<span class="badge ${badgeClass} video-tile-status">${escapeHtml(v.status || "pending")}</span>`
              : ""
          }
          <div class="video-tile-overlay">
            <div class="video-tile-caption">${escapeHtml(v.caption || "")}</div>
          </div>
        </div>`;
    })
    .join("");
}

// Separate profile photo (avatar) upload to Firebase Storage (kept separate from video uploads)
async function handleAvatarUpload(file) {
  if (!file || !state.user) return;
  if (!file.type.startsWith("image/")) {
    showToast("Please select an image file for your profile photo.");
    return;
  }
  if (file.size > UPLOAD_LIMITS.maxAvatarBytes) {
    showToast("Profile photo must be under 10 MB.");
    return;
  }
  const statusEl = $("avatar-upload-status");
  statusEl.classList.remove("hidden");
  statusEl.textContent = "Uploading profile photo…";
  try {
    const ext = file.type.includes("png") ? "png" : file.type.includes("webp") ? "webp" : "jpg";
    const sRef = storageRef(storage, `avatars/${state.user.uid}/avatar_${Date.now()}.${ext}`);
    const task = uploadBytesResumable(sRef, file, { contentType: file.type });
    await new Promise((resolve, reject) => {
      task.on(
        "state_changed",
        (snap) => {
          const pct = Math.round((snap.bytesTransferred / snap.totalBytes) * 100);
          statusEl.textContent = `Uploading profile photo… ${pct}%`;
        },
        reject,
        resolve
      );
    });
    const downloadUrl = await getDownloadURL(task.snapshot.ref);
    await updateDoc(doc(db, "Profiles", state.user.uid), {
      avatarUrl: downloadUrl.slice(0, 500),
      updatedAt: serverTimestamp(),
    });
    statusEl.textContent = "Profile photo updated!";
    setTimeout(() => statusEl.classList.add("hidden"), 2500);
  } catch (err) {
    statusEl.textContent = `Profile photo upload failed: ${err?.message || "check Storage rules"}`;
  }
}

// --- OWNER CONTROL CENTER ---
function renderOwnerPanel() {
  const all = state.allVideosForOwner;
  $("owner-stat-total").textContent = String(all.length);
  $("owner-stat-pending").textContent = String(all.filter((v) => v.status === "pending").length);
  $("owner-stat-approved").textContent = String(all.filter((v) => v.status === "approved").length);
  $("owner-stat-users").textContent = String(state.profiles.length);

  const filtered = all.filter((v) => v.status === state.ownerFilter);
  const list = $("owner-videos-list");
  if (!filtered.length) {
    list.innerHTML = `<div class="empty-state">No ${escapeHtml(state.ownerFilter)} videos.</div>`;
    return;
  }

  list.innerHTML = filtered
    .map(
      (v) => `
      <div class="card owner-video-card">
        <div class="owner-video-top">
          <img class="owner-thumb" src="${escapeHtml(v.thumbnailUrl || resolvePoster(v.posterKey))}" alt="" />
          <div style="flex:1;min-width:0">
            <div class="card-title">@${escapeHtml(v.creatorUsername || "creator")}</div>
            <p class="page-sub" style="margin:4px 0">${escapeHtml(v.caption || "")}</p>
            <div class="feed-meta-row">
              <span class="meta-pill">${escapeHtml(v.category || "General")}</span>
              <span class="meta-pill">${escapeHtml(v.languageCode || "en-IN")}</span>
              ${v.public_id ? `<span class="meta-pill">Cloudinary</span>` : ""}
            </div>
          </div>
        </div>
        <div class="btn-row">
          ${
            v.status !== "approved"
              ? `<button type="button" class="btn btn-primary btn-sm" data-owner-mod="approved" data-id="${escapeHtml(v.id)}">${v.status === "removed" || v.status === "rejected" || v.status === "hidden" ? "Restore" : "Approve"}</button>`
              : ""
          }
          ${
            v.status !== "removed" && v.status !== "rejected" && v.status !== "hidden"
              ? `<button type="button" class="btn btn-outline btn-sm" data-owner-mod="removed" data-id="${escapeHtml(v.id)}">Hide</button>`
              : ""
          }
          ${
            v.status !== "rejected"
              ? `<button type="button" class="btn btn-outline btn-sm" data-owner-mod="rejected" data-id="${escapeHtml(v.id)}">Reject</button>`
              : ""
          }
          <button type="button" class="btn btn-ghost btn-sm" data-owner-del="${escapeHtml(v.id)}">Delete</button>
        </div>
      </div>`
    )
    .join("");
}

// --- Wire UI Events ---
function wireEvents() {
  // Auth
  $("google-signin-btn").addEventListener("click", handleGoogleSignIn);
  $("toggle-owner-mode-btn").addEventListener("click", () => {
    state.ownerMode = !state.ownerMode;
    $("auth-owner-pill").classList.toggle("hidden", !state.ownerMode);
    $("toggle-owner-mode-btn").textContent = state.ownerMode
      ? "Back to Creator Login"
      : "Owner Control Login";
  });

  // Install buttons
  $("auth-install-btn").addEventListener("click", triggerInstallPrompt);
  $("profile-install-btn").addEventListener("click", triggerInstallPrompt);
  $("install-banner-btn").addEventListener("click", triggerInstallPrompt);
  $("install-banner-close").addEventListener("click", () => {
    $("install-banner").classList.add("hidden");
    sessionStorage.setItem("kabrazo_install_dismissed", "1");
  });

  // Top & Bottom Nav
  $("top-search-btn").addEventListener("click", () => switchTab("explore"));
  $("top-owner-btn").addEventListener("click", () => switchTab("owner"));
  $("owner-close-btn").addEventListener("click", () => switchTab("profile"));
  document.querySelectorAll("#bottom-nav .nav-item").forEach((btn) => {
    btn.addEventListener("click", () => switchTab(btn.dataset.tab));
  });

  // Explore
  const searchInput = $("explore-search-input");
  searchInput.addEventListener("input", () => {
    state.exploreQuery = searchInput.value;
    $("explore-search-clear").classList.toggle("hidden", !searchInput.value);
    clearTimeout(itunesTimer);
    if (state.exploreTab === "music") {
      itunesTimer = setTimeout(() => renderExplore(), 380);
    } else {
      renderExplore();
    }
  });
  $("explore-search-clear").addEventListener("click", () => {
    searchInput.value = "";
    state.exploreQuery = "";
    $("explore-search-clear").classList.add("hidden");
    renderExplore();
  });
  $("explore-language-select").addEventListener("change", (e) => {
    state.exploreLanguage = e.target.value;
    renderExplore();
  });
  document.querySelectorAll("[data-explore-tab]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.exploreTab = btn.dataset.exploreTab;
      document.querySelectorAll("[data-explore-tab]").forEach((b) => b.classList.toggle("active", b === btn));
      renderExplore();
    });
  });
  $("explore-category-chips").addEventListener("click", (e) => {
    const chip = e.target.closest("[data-cat]");
    if (!chip) return;
    state.exploreCategory = chip.dataset.cat;
    document.querySelectorAll("#explore-category-chips .chip").forEach((c) => c.classList.toggle("active", c === chip));
    renderExplore();
  });
  $("explore-results").addEventListener("click", async (e) => {
    const playBtn = e.target.closest("[data-play-url]");
    if (playBtn) {
      toggleAudioPreview(playBtn.dataset.playUrl);
      return;
    }
    const followBtn = e.target.closest("[data-explore-follow]");
    if (followBtn && state.user) {
      const targetUid = followBtn.dataset.exploreFollow;
      const username = followBtn.dataset.username || "creator";
      const following = state.myFollows.has(targetUid);
      const ref = doc(db, "Follows", safeId(`${state.user.uid}_${targetUid}`));
      try {
        if (following) await deleteDoc(ref);
        else {
          await setDoc(ref, {
            followerId: state.user.uid,
            followingId: targetUid,
            followingUsername: username.slice(0, 40),
            createdAt: serverTimestamp(),
          });
        }
      } catch (err) {
        showToast(err?.message || "Follow update failed.");
      }
      return;
    }
    const tile = e.target.closest("[data-open-video]");
    if (tile) {
      state.pendingSharedVideoId = tile.dataset.openVideo;
      renderFeed();
      switchTab("home");
      $("feed-container").scrollTop = 0;
    }
  });

  // Upload
  $("pick-gallery-btn").addEventListener("click", () => $("video-file-input").click());
  $("pick-camera-btn").addEventListener("click", () => $("video-camera-input").click());
  $("video-file-input").addEventListener("change", (e) => handlePickedVideo(e.target.files?.[0] || null));
  $("video-camera-input").addEventListener("change", (e) => handlePickedVideo(e.target.files?.[0] || null));
  $("poster-style-chips").addEventListener("click", (e) => {
    const chip = e.target.closest("[data-poster]");
    if (!chip) return;
    state.selectedPoster = chip.dataset.poster;
    document.querySelectorAll("#poster-style-chips .chip").forEach((c) => c.classList.toggle("active", c === chip));
  });
  $("submit-video-btn").addEventListener("click", handleSubmitVideo);
  $("upload-retry-btn").addEventListener("click", handleSubmitVideo);
  $("upload-go-home-btn").addEventListener("click", () => switchTab("home"));
  $("upload-another-btn").addEventListener("click", () => {
    state.pickedVideoFile = null;
    $("video-file-input").value = "";
    $("video-camera-input").value = "";
    $("upload-caption-input").value = "";
    $("upload-hashtags-input").value = "";
    $("picked-file-info").classList.add("hidden");
    $("upload-success-banner").classList.add("hidden");
    $("upload-progress-card").classList.add("hidden");
    renderUploadStepLog(buildAuthStepLog());
  });

  // Music picker sheet (online iTunes only)
  $("open-music-picker-btn").addEventListener("click", () => {
    $("music-sheet").classList.remove("hidden");
    const q = $("music-search-input").value.trim() || "Hindi songs";
    searchItunesOnline(q, $("music-results"), true);
  });
  $("music-close-btn").addEventListener("click", () => $("music-sheet").classList.add("hidden"));
  $("music-search-input").addEventListener("input", (e) => {
    clearTimeout(itunesTimer);
    itunesTimer = setTimeout(() => searchItunesOnline(e.target.value, $("music-results"), true), 380);
  });
  $("music-results").addEventListener("click", (e) => {
    const playBtn = e.target.closest("[data-play-url]");
    if (playBtn) {
      toggleAudioPreview(playBtn.dataset.playUrl);
      return;
    }
    const pickBtn = e.target.closest("[data-pick-track]");
    if (pickBtn) {
      state.selectedMusic = JSON.parse(pickBtn.dataset.pickTrack);
      const chip = $("selected-music-chip");
      chip.innerHTML = `<img src="${escapeHtml(state.selectedMusic.coverUrl || "./assets/icon-192.png")}" alt="" /><div><strong>${escapeHtml(state.selectedMusic.title)}</strong><div class="music-artist">${escapeHtml(state.selectedMusic.artist)}</div></div>`;
      chip.classList.remove("hidden");
      $("clear-music-btn").classList.remove("hidden");
      $("music-sheet").classList.add("hidden");
      showToast(`Attached: ${state.selectedMusic.title}`);
    }
  });
  $("clear-music-btn").addEventListener("click", () => {
    state.selectedMusic = null;
    $("selected-music-chip").classList.add("hidden");
    $("clear-music-btn").classList.add("hidden");
  });

  // Alerts mark as read
  $("alerts-list").addEventListener("click", async (e) => {
    const card = e.target.closest("[data-alert-id]");
    if (!card || !state.user) return;
    try {
      await updateDoc(doc(db, "Notifications", card.dataset.alertId), { read: true });
    } catch { /* ignore */ }
  });

  // Profile
  $("change-avatar-btn").addEventListener("click", () => $("avatar-file-input").click());
  $("avatar-file-input").addEventListener("change", (e) => handleAvatarUpload(e.target.files?.[0] || null));
  $("clear-last-upload-btn").addEventListener("click", () => {
    clearLastUploadLog();
    renderProfile();
  });
  $("signout-btn").addEventListener("click", async () => {
    clearSubscriptions();
    await signOut(auth);
  });
  document.querySelectorAll("[data-profile-tab]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.profileTab = btn.dataset.profileTab;
      document.querySelectorAll("[data-profile-tab]").forEach((b) => b.classList.toggle("active", b === btn));
      renderProfile();
    });
  });
  $("profile-video-grid").addEventListener("click", (e) => {
    const tile = e.target.closest("[data-open-video]");
    if (!tile) return;
    state.pendingSharedVideoId = tile.dataset.openVideo;
    renderFeed();
    switchTab("home");
    $("feed-container").scrollTop = 0;
  });

  // Edit profile sheet
  $("edit-profile-btn").addEventListener("click", () => {
    $("edit-displayname-input").value = state.profile?.displayName || "";
    $("edit-username-input").value = state.profile?.username || "";
    $("edit-bio-input").value = state.profile?.bio || "";
    $("edit-profile-sheet").classList.remove("hidden");
  });
  $("edit-profile-close-btn").addEventListener("click", () => $("edit-profile-sheet").classList.add("hidden"));
  $("edit-profile-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    if (!state.user) return;
    const displayName = $("edit-displayname-input").value.trim().slice(0, 60);
    const username = $("edit-username-input").value.trim().toLowerCase().replace(/[^a-z0-9_]/g, "_").slice(0, 40);
    const bio = $("edit-bio-input").value.trim().slice(0, 300);
    if (username.length < 3) {
      showToast("Username must be at least 3 characters.");
      return;
    }
    try {
      await updateDoc(doc(db, "Profiles", state.user.uid), {
        displayName,
        username,
        bio,
        updatedAt: serverTimestamp(),
      });
      $("edit-profile-sheet").classList.add("hidden");
      showToast("Profile saved!");
    } catch (err) {
      showToast(err?.message || "Could not update profile.");
    }
  });

  // Owner panel
  document.querySelectorAll("[data-owner-filter]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.ownerFilter = btn.dataset.ownerFilter;
      document.querySelectorAll("[data-owner-filter]").forEach((b) => b.classList.toggle("active", b === btn));
      renderOwnerPanel();
    });
  });
  $("owner-videos-list").addEventListener("click", async (e) => {
    const modBtn = e.target.closest("[data-owner-mod]");
    if (modBtn && state.isOwner) {
      const nextStatus = modBtn.dataset.ownerMod;
      try {
        await updateDoc(doc(db, "Videos", modBtn.dataset.id), {
          status: nextStatus,
          updatedAt: serverTimestamp(),
        });
        showToast(`Video marked ${nextStatus}`);
      } catch (err) {
        showToast(err?.message || "Moderation update failed.");
      }
      return;
    }
    const delBtn = e.target.closest("[data-owner-del]");
    if (delBtn && state.isOwner) {
      try {
        await deleteDoc(doc(db, "Videos", delBtn.dataset.ownerDel));
        showToast("Video deleted");
      } catch (err) {
        showToast(err?.message || "Delete failed.");
      }
    }
  });
}

// Boot
populateSelects();
wireEvents();
registerServiceWorker();
renderUploadStepLog(buildAuthStepLog());
