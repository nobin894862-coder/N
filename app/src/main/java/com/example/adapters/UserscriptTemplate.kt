package com.example.adapters

object UserscriptTemplate {

    fun generate(token: String): String {
        val safeToken = token.trim().ifBlank { "signalpulse-local" }
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", "")
            .replace("\r", "")
        return """
// ==UserScript==
// @name         SignalPulse AI Auto Bridge v2.1
// @namespace    https://signalpulse.local
// @version      2.1
// @description  Reads live visible price accurately from high-DPI canvas/DOM charts (Quotex, IQ Option, Pocket Option, TradingView) and sends to SignalPulse AI on 127.0.0.1:$LOCAL_BRIDGE_PORT.
// @match        *://*/*
// @run-at       document-start
// @grant        GM_xmlhttpRequest
// @grant        GM_getValue
// @grant        GM_setValue
// @grant        unsafeWindow
// @connect      127.0.0.1
// ==/UserScript==

(function () {
  'use strict';
  const win = (typeof unsafeWindow !== 'undefined') ? unsafeWindow : window;
  if (win.top !== win.self) return;

  const ENDPOINT = 'http://127.0.0.1:$LOCAL_BRIDGE_PORT/update';
  const TOKEN = '$safeToken';
  const STORE_KEY = 'sp_v21_price_sel_' + location.hostname;
  const SYM_KEY = 'sp_v21_sym_sel_' + location.hostname;

  // Automatically wipe old v1 selectors that may have latched onto payout percentages like "77%"
  let priceSelector = GM_getValue(STORE_KEY, '');
  let symSelector = GM_getValue(SYM_KEY, '');
  let lastSent = 0;
  let lastPrice = 0;
  let pickMode = '';
  let btn = null;

  const canvasRecent = [];
  const canvasSeenCount = new Map();
  let latestCanvasPrice = NaN;
  let latestCanvasPriceAt = 0;

  function parsePrice(text) {
    if (!text) return NaN;
    const raw = String(text).trim();
    if (!raw || raw.includes('%') || raw.includes('$') || /^\d{1,2}:\d{2}/.test(raw)) return NaN;
    const cleaned = raw.replace(/,/g, '');
    const exactDec = cleaned.match(/^\d{1,7}\.\d{2,6}$/);
    if (exactDec) return parseFloat(exactDec[0]);
    const embedded = cleaned.match(/\b\d{1,7}\.\d{2,6}\b/);
    if (embedded) return parseFloat(embedded[0]);
    return NaN;
  }

  function cleanSymbol(raw) {
    return String(raw || '')
      .replace(/\d{1,3}\s*%/g, '')
      .replace(/\s+\d+(\.\d+)?$/g, '')
      .replace(/[^\w\/() \-]/g, ' ')
      .replace(/\s+/g, ' ')
      .trim()
      .slice(0, 24);
  }

  function detectSymbol() {
    if (symSelector) {
      const el = document.querySelector(symSelector);
      const cleaned = el ? cleanSymbol(el.textContent) : '';
      if (cleaned) return cleaned;
    }
    const nodes = document.querySelectorAll('[class*="pair"], [class*="asset"], [class*="symbol"], button, div, span');
    for (let i = 0; i < Math.min(nodes.length, 320); i++) {
      const txt = nodes[i].textContent;
      if (!txt || txt.length > 42) continue;
      const m = txt.toUpperCase().match(/\b([A-Z]{3})\/([A-Z]{3})(\s*\(?OTC\)?)?/);
      if (m) return m[1] + '/' + m[2] + (m[3] ? ' (OTC)' : '');
      if (/\bGOLD\s*\(?OTC\)?/i.test(txt)) return 'GOLD (OTC)';
    }
    const text = (document.title + ' ' + location.pathname).toUpperCase();
    const pair = text.match(/([A-Z]{3})[\/\-_ ]?([A-Z]{3})(\s*\(?OTC\)?)?/);
    if (pair) return pair[1] + '/' + pair[2] + (pair[3] ? ' (OTC)' : '');
    if (text.includes('GOLD') || text.includes('XAU')) return text.includes('OTC') ? 'GOLD (OTC)' : 'XAU/USD';
    if (text.includes('BTC')) return 'BTC/USD';
    return 'ACTIVE';
  }

  function installCanvasObserver() {
    try {
      const ctxProto = win.CanvasRenderingContext2D && win.CanvasRenderingContext2D.prototype;
      if (!ctxProto || ctxProto.__spV21Wrapped) return;
      const origFillText = ctxProto.fillText;
      ctxProto.__spV21Wrapped = true;
      ctxProto.fillText = function (text, x, y) {
        try {
          const canvas = this && this.canvas;
          if (canvas && canvas.width >= 200 && canvas.height >= 120) {
            const raw = String(text || '').trim();
            if (raw.length >= 4 && raw.length <= 12 && !raw.includes(':') && !raw.includes('%') && !raw.includes('$')) {
              const val = parsePrice(raw);
              if (isFinite(val) && val > 0) {
                // High-DPI Android fix: check BOTH CSS pixel width AND transformed physical pixel coordinate!
                let rightSide = false;
                try {
                  const rect = canvas.getBoundingClientRect ? canvas.getBoundingClientRect() : null;
                  const cssW = (rect && rect.width > 50) ? rect.width : canvas.width;
                  if (x >= cssW * 0.55) rightSide = true;
                } catch (_) {}
                try {
                  if (!rightSide && typeof this.getTransform === 'function') {
                    const m = this.getTransform();
                    const devX = m.e + x * m.a;
                    if (devX >= canvas.width * 0.55) rightSide = true;
                  }
                } catch (_) {}
                if (!rightSide && x >= canvas.width * 0.55) rightSide = true;

                if (rightSide) {
                  const now = Date.now();
                  canvasRecent.push({ val, raw, t: now });
                  if (canvasRecent.length > 48) canvasRecent.shift();

                  const count = (canvasSeenCount.get(raw) || 0) + 1;
                  canvasSeenCount.set(raw, count);
                  if (canvasSeenCount.size > 180) {
                    canvasSeenCount.delete(canvasSeenCount.keys().next().value);
                  }

                  const vals = canvasRecent.map(r => r.val).sort((a, b) => a - b);
                  const median = vals[Math.floor(vals.length / 2)] || val;
                  const nearScale = Math.abs(val - median) / Math.max(median, 1e-6) < 0.04;
                  // Grid axis labels end in 00/50/000 or repeat constantly; live price badge changes value!
                  const endsRound = /(00|20|40|50|60|80|000)$/.test(raw);
                  const isMovingTick = !endsRound || count <= 5;
                  if (nearScale && isMovingTick) {
                    latestCanvasPrice = val;
                    latestCanvasPriceAt = now;
                  }
                }
              }
            }
          }
        } catch (_) {}
        return origFillText.apply(this, arguments);
      };
    } catch (_) {}
  }

  installCanvasObserver();

  function buildSelector(el) {
    if (!el || el.nodeType !== 1) return '';
    if (el.id) return '#' + CSS.escape(el.id);
    const parts = [];
    let cur = el;
    for (let i = 0; i < 4 && cur && cur.nodeType === 1; i++) {
      let part = cur.tagName.toLowerCase();
      if (cur.classList && cur.classList.length) {
        const cls = Array.from(cur.classList).slice(0, 2).map(c => '.' + CSS.escape(c)).join('');
        if (cls) part += cls;
      }
      parts.unshift(part);
      cur = cur.parentElement;
    }
    return parts.join(' > ');
  }

  function updatePill(text, ok) {
    if (!btn) return;
    btn.textContent = text;
    if (ok === true) {
      btn.style.background = '#0b2e24';
      btn.style.color = '#34d399';
      btn.style.borderColor = '#10b981';
    } else if (ok === false) {
      btn.style.background = '#33111a';
      btn.style.color = '#fb7185';
      btn.style.borderColor = '#f43f5e';
    }
  }

  function pushPrice(symbol, price) {
    if (!isFinite(price) || price <= 0) return;
    const cleanSym = cleanSymbol(symbol) || 'ACTIVE';
    const now = Date.now();
    lastSent = now;
    lastPrice = price;
    if (btn) btn.textContent = cleanSym + ' · ' + price;

    GM_xmlhttpRequest({
      method: 'POST',
      url: ENDPOINT,
      headers: {
        'Content-Type': 'application/json',
        'X-Bridge-Token': TOKEN
      },
      data: JSON.stringify({ symbol: cleanSym, price, ts: Math.floor(now / 1000) }),
      timeout: 2200,
      onload: (resp) => {
        if (resp && resp.status >= 200 && resp.status < 300) {
          updatePill(cleanSym + ' · ' + price, true);
        } else {
          updatePill('টোকেন অমিল (' + (resp ? resp.status : '?') + ')', false);
        }
      },
      onerror: () => {
        updatePill('অ্যাপ বন্ধ / ' + price, false);
      }
    });
  }

  function tickLoop() {
    const now = Date.now();
    if (now - lastSent < 700) return;
    if (isFinite(latestCanvasPrice) && latestCanvasPrice > 0 && (now - latestCanvasPriceAt) < 5000) {
      if (latestCanvasPrice !== lastPrice || now - lastSent > 2500) {
        pushPrice(detectSymbol(), latestCanvasPrice);
      }
      return;
    }
    if (!priceSelector) return;
    const el = document.querySelector(priceSelector);
    if (!el) return;
    const price = parsePrice(el.textContent);
    if (!isFinite(price) || price <= 0) return;
    if (price !== lastPrice || now - lastSent > 2500) {
      pushPrice(detectSymbol(), price);
    }
  }

  function mountUi() {
    if (!document.documentElement) return;
    // Remove any old v1 pill so duplicate pills never confuse the user
    const oldPill = document.getElementById('sp-bridge-pill');
    if (oldPill) oldPill.remove();
    if (btn) return;

    btn = document.createElement('div');
    btn.id = 'sp-bridge-pill-v2';
    btn.textContent = 'Pulse v2.1: অটো';
    Object.assign(btn.style, {
      position: 'fixed',
      right: '12px',
      bottom: '84px',
      zIndex: '2147483647',
      padding: '8px 12px',
      borderRadius: '999px',
      background: '#2e2408',
      color: '#f5b700',
      border: '1px solid #f5b700',
      fontSize: '12px',
      fontWeight: '700',
      fontFamily: 'system-ui, sans-serif',
      boxShadow: '0 4px 14px rgba(0,0,0,0.45)',
      userSelect: 'none'
    });
    document.documentElement.appendChild(btn);

    btn.addEventListener('click', (e) => {
      e.stopPropagation();
      e.preventDefault();
      if (isFinite(latestCanvasPrice) && latestCanvasPrice > 0) {
        pushPrice(detectSymbol(), latestCanvasPrice);
        return;
      }
      const entered = window.prompt('চার্টের লাইভ প্রাইস লিখুন (যেমন 128.610):', lastPrice > 0 ? String(lastPrice) : '');
      const manualVal = parseFloat((entered || '').replace(/,/g, '').trim());
      if (isFinite(manualVal) && manualVal > 0) {
        pushPrice(detectSymbol(), manualVal);
      } else if (!pickMode) {
        pickMode = 'price';
        btn.textContent = 'প্রাইস ট্যাপ করুন';
        btn.style.background = '#082b36';
        btn.style.color = '#22d3ee';
        btn.style.borderColor = '#06b6d4';
      }
    });
  }

  document.addEventListener('click', (e) => {
    if (!pickMode || e.target === btn) return;
    e.preventDefault();
    e.stopPropagation();
    const target = e.target;
    const val = parsePrice(target.textContent);
    if (!isFinite(val) || val <= 0) {
      updatePill('সঠিক প্রাইস নয় (% বাদ)!', false);
      pickMode = '';
      return;
    }
    priceSelector = buildSelector(target);
    GM_setValue(STORE_KEY, priceSelector);
    pickMode = '';
    pushPrice(detectSymbol(), val);
  }, true);

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', mountUi);
  } else {
    mountUi();
  }
  setTimeout(mountUi, 1200);
  setInterval(tickLoop, 800);
})();
        """.trimIndent()
    }
}
