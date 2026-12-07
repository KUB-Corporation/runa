(() => {
  const forceSyncBtn = document.getElementById("forceSyncBtn");
  const testNotifyBtn = document.getElementById("testNotifyBtn");
  const diagLastSync = document.getElementById("diagLastSync");
  const diagVersion = document.getElementById("diagVersion");
  if (diagVersion) {
    diagVersion.textContent = window.RUNA_CONFIG?.APP_VERSION || "1.1.0";
  }

  const settingsConfig = [
    {
      id: "notifyScheduleToggle",
      storageKey: "runa.notifyScheduleEnabled",
      nativeGet: "isScheduleNotifyEnabled",
      nativeSet: "setScheduleNotifyEnabled",
      onMessage: "Сповіщення про зміни графіка увімкнено",
      offMessage: "Сповіщення про зміни графіка вимкнено"
    },
    {
      id: "notifyPowerEventsToggle",
      storageKey: "runa.notifyPowerEventsEnabled",
      nativeGet: "isPowerEventNotifyEnabled",
      nativeSet: "setPowerEventNotifyEnabled",
      onMessage: "Сповіщення про світло увімкнено",
      offMessage: "Сповіщення про світло вимкнено"
    },
    {
      id: "warn15MinToggle",
      storageKey: "runa.warn15MinEnabled",
      nativeGet: "isWarn15MinEnabled",
      nativeSet: "setWarn15MinEnabled",
      onMessage: "Попередження за 15 хв увімкнено",
      offMessage: "Попередження за 15 хв вимкнено"
    }
  ];

  for (const cfg of settingsConfig) {
    const toggle = document.getElementById(cfg.id);
    if (!toggle) continue;

    let initialEnabled = true;
    try {
      const nativeGetter = window.RunaNative?.[cfg.nativeGet];
      if (typeof nativeGetter === "function") {
        initialEnabled = Boolean(nativeGetter.call(window.RunaNative));
        localStorage.setItem(cfg.storageKey, String(initialEnabled));
      } else {
        const saved = localStorage.getItem(cfg.storageKey);
        if (cfg.id === "notifyScheduleToggle") {
          const permissionGranted = typeof window.Notification === "function" &&
            window.Notification.permission === "granted";
          initialEnabled = saved === "true" && permissionGranted;
          if (saved === "true" && !permissionGranted) {
            localStorage.setItem(cfg.storageKey, "false");
          }
        } else {
          initialEnabled = saved === null ? true : saved === "true";
        }
      }
    } catch {
      initialEnabled = cfg.id !== "notifyScheduleToggle";
    }
    toggle.checked = initialEnabled;

    toggle.addEventListener("change", async (event) => {
      let enabled = event.currentTarget.checked;
      const requestedEnabled = enabled;
      const nativeSetter = window.RunaNative?.[cfg.nativeSet];
      if (cfg.id === "notifyScheduleToggle" && enabled && typeof nativeSetter !== "function") {
        if (typeof window.Notification !== "function") {
          enabled = false;
          window.RunaUI.showToast("Цей браузер не підтримує сповіщення");
        } else {
          try {
            let permission = window.Notification.permission;
            if (permission === "default") {
              permission = await window.Notification.requestPermission();
            }
            if (permission !== "granted") {
              enabled = false;
              window.RunaUI.showToast("Надайте браузеру дозвіл на сповіщення");
            }
          } catch (error) {
            enabled = false;
            console.error("Could not request notification permission", error);
            window.RunaUI.showToast("Не вдалося отримати дозвіл на сповіщення");
          }
        }
        toggle.checked = enabled;
      }

      try {
        localStorage.setItem(cfg.storageKey, String(enabled));
      } catch {
        // Local storage is optional in restricted WebViews.
      }
      try {
        if (typeof nativeSetter === "function") {
          nativeSetter.call(window.RunaNative, enabled);
        }
        if (enabled && typeof window.RunaNative?.requestNotificationPermission === "function") {
          window.RunaNative.requestNotificationPermission();
        }
      } catch {
        // Ignore native bridge errors.
      }
      if (cfg.id !== "notifyScheduleToggle" || enabled || !requestedEnabled) {
        window.RunaUI.showToast(enabled ? cfg.onMessage : cfg.offMessage);
      }
    });
  }

  if (forceSyncBtn) {
    forceSyncBtn.addEventListener("click", () => {
      try {
        if (typeof window.RunaNative?.forceSyncNow === "function") {
          window.RunaNative.forceSyncNow();
        } else {
          window.RunaNative?.refreshStatus?.();
        }
      } catch {
        // Ignore bridge errors.
      }
      window.dispatchEvent(new CustomEvent("runa:refresh", { detail: { manual: true } }));
    });
  }

  if (testNotifyBtn) {
    testNotifyBtn.addEventListener("click", async () => {
      try {
        if (typeof window.RunaNative?.sendTestNotification === "function") {
          const sent = window.RunaNative.sendTestNotification();
          window.RunaUI.showToast(sent
            ? "Тестове сповіщення надіслано"
            : "Надайте системний дозвіл на сповіщення");
          return;
        }
        if (typeof window.Notification === "function") {
          let permission = window.Notification.permission;
          if (permission === "default") {
            permission = await window.Notification.requestPermission();
          }
          if (permission === "granted") {
            new window.Notification("Runa · Тестове сповіщення", {
              body: "Система сповіщень працює коректно.",
              icon: "icon/logo.png"
            });
            window.RunaUI.showToast("Тестове сповіщення надіслано");
            return;
          }
        }
      } catch (error) {
        console.error("Could not show test notification", error);
        window.RunaUI.showToast("Не вдалося показати тестове сповіщення");
        return;
      }
      if (typeof window.RunaNative?.sendTestNotification === "function") {
        window.RunaUI.showToast("Надайте системний дозвіл на сповіщення");
      } else if (typeof window.Notification !== "function") {
        window.RunaUI.showToast("Цей браузер не підтримує сповіщення");
      } else if (window.Notification.permission !== "granted") {
        window.RunaUI.showToast("Надайте браузеру дозвіл на сповіщення");
      }
    });
  }

  window.addEventListener("runa:sync-meta", (event) => {
    if (!diagLastSync) return;
    const text = event.detail?.lastSyncText;
    if (text) diagLastSync.textContent = text;
  });
})();
