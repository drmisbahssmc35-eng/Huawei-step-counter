/* Progress Pal bridge: stands in for the Capacitor plugins of the standalone app. */
(function () {
  var B = window.AndroidBridge;
  var backHandler = null, exited = false;
  window.Capacitor = { isNativePlatform: function () { return true; }, Plugins: {
    TextToSpeech: {
      speak: function (o) { if (!B || !B.ttsAvailable()) return Promise.reject(new Error("no voice")); B.speak(o.text || ""); return Promise.resolve(); },
      stop: function () { if (B) B.stop(); return Promise.resolve(); }
    },
    Browser: { open: function (o) { if (B) B.openUrl(o.url); return Promise.resolve(); } },
    AppLauncher: { openUrl: function (o) { if (B) B.openUrl(o.url); return Promise.resolve({ completed: true }); } },
    App: {
      addListener: function (name, fn) { if (name === "backButton") backHandler = fn; return Promise.resolve({ remove: function () {} }); },
      exitApp: function () { exited = true; }
    }
  } };
  /* Android back: true if the app handled it (closed a dialog / went back), false to leave the screen. */
  window.appBack = function () { if (!backHandler) return false; exited = false; backHandler(); return !exited; };
  /* Keep a copy of the progress in Progress Pal (home card). */
  var KEY = "oag_state_v1", setItem = Storage.prototype.setItem;
  Storage.prototype.setItem = function (k, v) { setItem.apply(this, arguments); if (k === KEY && B && B.saveState) try { B.saveState(String(v)); } catch (e) {} };
  /* Progress from the standalone app: its "ডেটা ব্যাকআপ" code on the clipboard is offered for import. */
  try {
    var c = B && B.clipboard ? B.clipboard() : "";
    if (c && c.charAt(0) === "{" && c !== localStorage.getItem("pp_imported")) {
      var o = JSON.parse(c);
      if (o && Array.isArray(o.attempts) && c !== localStorage.getItem(KEY)) {
        var lessons = o.lessonsRead ? Object.keys(o.lessonsRead).length : 0;
        if (confirm("ক্লিপবোর্ডে অর্থো অ্যাপ্রোচ গুরুর ব্যাকআপ পাওয়া গেছে (⭐ " + (o.xp || 0) + " XP, " + lessons + "টি লেসন, " + o.attempts.length + "টি টেস্ট)।\n\nএই অগ্রগতি Progress Pal-এ আনবেন? (এখানকার আগের অগ্রগতি বদলে যাবে)")) {
          localStorage.setItem(KEY, c);
        }
        localStorage.setItem("pp_imported", c);
      }
    }
  } catch (e) {}
})();
