/* LauncherWallPanel Pill Card v0.3.2
 * Shows clock, localized date, weather, indoor temp, and smart per-device battery:
 * 1) Uses navigator.getBattery() when available (HTTPS / secure context)
 * 2) Otherwise evaluates optional battery_rules (user_match / ua_match) for local HTTP
 * 3) If no device battery is available, hides the battery indicator cleanly
 */

const WEATHER_ICONS = {
  sunny: "☀️",
  "clear-night": "🌙",
  partlycloudy: "⛅",
  cloudy: "☁️",
  rainy: "🌧️",
  pouring: "⛈️",
  "lightning-rainy": "⛈️",
  lightning: "🌩️",
  snowy: "❄️",
  "snowy-rainy": "🌨️",
  fog: "🌫️",
  windy: "💨",
  "windy-variant": "💨",
  hail: "🌨️",
  exceptional: "⚠️",
};

class LauncherWallPanelPillCard extends HTMLElement {
  constructor() {
    super();
    this.attachShadow({ mode: "open" });
    this._config = {};
    this._hass = null;
    this._battery = null;
    this._batteryLevel = null;
    this._batteryCharging = false;
    this._timer = null;
    this._batteryListenersBound = false;
  }

  setConfig(config) {
    this._config = {
      floating: true,
      position: "bottom-left",
      indoor_label: "Indoor",
      show_battery: true,
      ...config,
    };
    this._render();
  }

  set hass(hass) {
    this._hass = hass;
    this._render();
  }

  connectedCallback() {
    this._initBattery();
    this._timer = setInterval(() => this._render(), 15000);
    this._render();
  }

  disconnectedCallback() {
    if (this._timer) {
      clearInterval(this._timer);
      this._timer = null;
    }
  }

  async _initBattery() {
    if (this._batteryListenersBound) return;
    if (typeof navigator === "undefined" || typeof navigator.getBattery !== "function") {
      return;
    }
    try {
      const bat = await navigator.getBattery();
      this._battery = bat;
      this._batteryListenersBound = true;
      const update = () => {
        this._batteryLevel = Math.round(bat.level * 100);
        this._batteryCharging = Boolean(bat.charging);
        this._render();
      };
      update();
      bat.addEventListener("levelchange", update);
      bat.addEventListener("chargingchange", update);
    } catch (_err) {
      // Browser blocked or does not support Battery Status API
    }
  }

  _resolveMappedBattery() {
    if (!this._hass) return null;

    const ua = (typeof navigator !== "undefined" ? navigator.userAgent : "") || "";
    const uaLower = ua.toLowerCase();
    const userName = ((this._hass.user && this._hass.user.name) || "").toLowerCase();
    const rules = Array.isArray(this._config.battery_rules) ? this._config.battery_rules : [];

    for (const rule of rules) {
      if (!rule || typeof rule !== "object") continue;

      if (rule.user_match) {
        const um = String(rule.user_match).toLowerCase();
        if (!userName.includes(um)) continue;
      }
      if (rule.ua_match) {
        const am = String(rule.ua_match).toLowerCase();
        if (!uaLower.includes(am)) continue;
      }
      if (rule.ua_exclude) {
        const ax = String(rule.ua_exclude).toLowerCase();
        if (uaLower.includes(ax)) continue;
      }

      if (!rule.battery_entity) {
        return { hidden: true };
      }

      const ent = this._hass.states[rule.battery_entity];
      if (!ent || isNaN(Number(ent.state))) {
        return { hidden: true };
      }

      let charging = false;
      if (rule.charging_entity) {
        const ce = this._hass.states[rule.charging_entity];
        if (ce && ce.state) {
          const st = String(ce.state).toLowerCase();
          charging = st === "on" || st === "charging" || st === "full";
        }
      }

      return {
        level: Math.round(Number(ent.state)),
        charging,
      };
    }

    if (this._config.fallback_battery_entity) {
      const fb = this._hass.states[this._config.fallback_battery_entity];
      if (fb && !isNaN(Number(fb.state))) {
        let charging = false;
        if (this._config.fallback_charging_entity) {
          const fc = this._hass.states[this._config.fallback_charging_entity];
          if (fc && fc.state) {
            const st = String(fc.state).toLowerCase();
            charging = st === "on" || st === "charging" || st === "full";
          }
        }
        return {
          level: Math.round(Number(fb.state)),
          charging,
        };
      }
    }

    return null;
  }

  _getPositionCss() {
    if (!this._config.floating) {
      return "position: relative;";
    }
    const pos = this._config.position || "bottom-left";
    const map = {
      "bottom-left": "position: fixed; bottom: 14px; left: 14px;",
      "bottom-right": "position: fixed; bottom: 14px; right: 14px;",
      "top-left": "position: fixed; top: 14px; left: 14px;",
      "top-right": "position: fixed; top: 14px; right: 14px;",
    };
    return `${map[pos] || map["bottom-left"]} z-index: 999; pointer-events: none;`;
  }

  _render() {
    if (!this.shadowRoot) return;

    const now = new Date();
    const lang = (this._hass && this._hass.locale && this._hass.locale.language) || navigator.language || "es";
    const hh = String(now.getHours()).padStart(2, "0");
    const mm = String(now.getMinutes()).padStart(2, "0");

    let dateStr = "";
    try {
      const weekday = new Intl.DateTimeFormat(lang, { weekday: "short" }).format(now);
      const month = new Intl.DateTimeFormat(lang, { month: "short" }).format(now);
      const capDay = weekday.charAt(0).toUpperCase() + weekday.slice(1).replace(".", "");
      const cleanMonth = month.replace(".", "");
      dateStr = `${capDay} ${now.getDate()} ${cleanMonth}`;
    } catch (_e) {
      dateStr = now.toLocaleDateString();
    }

    let weatherHtml = "";
    if (this._hass && this._config.weather_entity) {
      const w = this._hass.states[this._config.weather_entity];
      if (w) {
        const ico = WEATHER_ICONS[w.state] || "🌤️";
        const temp = w.attributes && w.attributes.temperature !== undefined
          ? `${Math.round(Number(w.attributes.temperature))}°`
          : "";
        weatherHtml = `<span class="weather">${ico} ${temp}</span>`;
      }
    }

    const subParts = [dateStr];

    if (this._hass && this._config.indoor_temp_entity) {
      const t = this._hass.states[this._config.indoor_temp_entity];
      if (t && t.state !== "unavailable" && t.state !== "unknown") {
        const label = this._config.indoor_label || "Indoor";
        subParts.push(`${label} ${t.state}°`);
      }
    }

    if (this._config.show_battery !== false) {
      let level = this._batteryLevel;
      let charging = this._batteryCharging;

      if (level === null) {
        const mapped = this._resolveMappedBattery();
        if (mapped && !mapped.hidden) {
          level = mapped.level;
          charging = mapped.charging;
        }
      }

      if (level !== null) {
        const batIco = charging ? "⚡" : "🔋";
        const batCol = charging
          ? "#4ade80"
          : level <= 20
            ? "#f87171"
            : level <= 35
              ? "#fbbf24"
              : "inherit";
        subParts.push(`<span class="bat" style="color:${batCol}">${batIco}${level}%</span>`);
      }
    }

    this.shadowRoot.innerHTML = `
      <style>
        :host {
          display: block;
          ${this._getPositionCss()}
        }
        .pill {
          background: rgba(15, 23, 42, 0.54);
          backdrop-filter: blur(8px);
          -webkit-backdrop-filter: blur(8px);
          border: 1px solid rgba(255, 255, 255, 0.18);
          border-radius: 14px;
          box-shadow: 0 4px 14px rgba(0, 0, 0, 0.4);
          color: #f8fafc;
          padding: 8px 13px;
          font-family: var(--primary-font-family, system-ui, -apple-system, sans-serif);
          line-height: 1.25;
          user-select: none;
        }
        .top {
          display: flex;
          align-items: baseline;
          gap: 8px;
        }
        .time {
          font-size: 28px;
          font-weight: 700;
          letter-spacing: -0.5px;
          line-height: 1;
        }
        .weather {
          font-size: 13px;
          opacity: 0.92;
        }
        .sub {
          margin-top: 2px;
          font-size: 11px;
          opacity: 0.82;
          white-space: nowrap;
        }
        .bat {
          font-weight: 600;
        }
      </style>
      <div class="pill">
        <div class="top">
          <span class="time">${hh}:${mm}</span>
          ${weatherHtml}
        </div>
        <div class="sub">${subParts.join(" · ")}</div>
      </div>
    `;
  }

  getCardSize() {
    return 1;
  }
}

if (!customElements.get("launcher-wallpanel-pill-card")) {
  customElements.define("launcher-wallpanel-pill-card", LauncherWallPanelPillCard);
}

window.customCards = window.customCards || [];
window.customCards.push({
  type: "launcher-wallpanel-pill-card",
  name: "LauncherWallPanel Pill Card",
  description: "Floating clock, weather, and smart per-device battery pill.",
});
