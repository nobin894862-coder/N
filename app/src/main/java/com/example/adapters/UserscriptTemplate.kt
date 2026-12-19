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
// @name         SignalPulse AI Auto Bridge
// @namespace    https://signalpulse.local
// @version      1.0
// @description  Send visible price & active chart pair from Firefox Nightly Android directly to SignalPulse AI on 127.0.0.1:8787 (no PC needed).
// @match        *://*/*
// @grant        GM_xmlhttpRequest
// @grant        GM_getValue
// @grant        GM_setValue
// @connect      127.0.0.1
// ==/UserScript==

(function () {
  'use strict';
  if (window.top !== window.self) return;

  const ENDPOINT = 'http://127.0.0.1:$LOCAL_BRIDGE_PORT/update';
  const TOKEN = '$safeToken';
  const STORE_KEY = 'sp_price_selector_' + location.hostname;
  const SYM_KEY = 'sp_sym_selector_' + location.hostname;

  let priceSelector = GM_getValue(STORE_KEY, '');
  let symSelector = GM_getValue(SYM_KEY, '');
  let lastSent = 0;
  let lastPrice = 0;
  let pickMode = '';

  const btn = document.createElement('div');
  btn.id = 'sp-bridge-pill';
  btn.textContent = priceSelector ? 'Pulse ●' : 'Pulse: সেট';
  Object.assign(btn.style, {
    position: 'fixed',
    right: '12px',
    bottom: '84px',
    zIndex: '2147483647',
    padding: '8px 12px',
    borderRadius: '999px',
    background: priceSelector ? '#0b2e24' : '#2e2408',
    color: priceSelector ? '#34d399' : '#f5b700',
    border: '1px solid ' + (priceSelector ? '#10b981' : '#f5b700'),
    fontSize: '12px',
    fontWeight: '700',
    fontFamily: 'system-ui, sans-serif',
    boxShadow: '0 4px 14px rgba(0,0,0,0.45)',
    userSelect: 'none'
  });
  document.documentElement.appendChild(btn);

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

  function parsePrice(text) {
    if (!text) return NaN;
    const m = text.replace(/,/g, '').match(/\d+(?:\.\d{1,6})?/);
    return m ? parseFloat(m[0]) : NaN;
  }

  function detectSymbol() {
    if (symSelector) {
      const el = document.querySelector(symSelector);
      if (el && el.textContent.trim()) return el.textContent.trim().slice(0, 24);
    }
    const text = (document.title + ' ' + location.pathname).toUpperCase();
    const pair = text.match(/([A-Z]{3})[\/\-_ ]?([A-Z]{3})(\s*\(?OTC\)?)?/);
    if (pair) return pair[1] + '/' + pair[2] + (pair[3] ? ' (OTC)' : '');
    if (text.includes('GOLD') || text.includes('XAU')) return text.includes('OTC') ? 'GOLD (OTC)' : 'XAU/USD';
    if (text.includes('BTC')) return 'BTC/USD';
    return 'ACTIVE';
  }

  function sendTick() {
    if (!priceSelector) return;
    const now = Date.now();
    if (now - lastSent < 750) return;
    const el = document.querySelector(priceSelector);
    if (!el) return;
    const price = parsePrice(el.textContent);
    if (!isFinite(price) || price <= 0 || price === lastPrice) return;
    lastSent = now;
    lastPrice = price;
    const symbol = detectSymbol();
    btn.textContent = symbol + ' ' + price;

    GM_xmlhttpRequest({
      method: 'POST',
      url: ENDPOINT,
      headers: {
        'Content-Type': 'application/json',
        'X-Bridge-Token': TOKEN
      },
      data: JSON.stringify({ symbol, price, ts: Math.floor(now / 1000) }),
      timeout: 2000,
      onload: () => {
        btn.style.borderColor = '#10b981';
        btn.style.color = '#34d399';
      },
      onerror: () => {
        btn.style.borderColor = '#f43f5e';
        btn.style.color = '#fb7185';
      }
    });
  }

  btn.addEventListener('click', (e) => {
    e.stopPropagation();
    e.preventDefault();
    if (!pickMode) {
      pickMode = 'price';
      btn.textContent = 'প্রাইসে ট্যাপ করুন';
      btn.style.background = '#082b36';
      btn.style.color = '#22d3ee';
    } else {
      pickMode = '';
      btn.textContent = priceSelector ? 'Pulse ●' : 'Pulse: সেট';
    }
  });

  document.addEventListener('click', (e) => {
    if (!pickMode || e.target === btn) return;
    e.preventDefault();
    e.stopPropagation();
    if (pickMode === 'price') {
      const sel = buildSelector(e.target);
      const val = parsePrice(e.target.textContent);
      if (!isFinite(val) || val <= 0) {
        btn.textContent = 'সঠিক প্রাইস নয়!';
        return;
      }
      priceSelector = sel;
      GM_setValue(STORE_KEY, sel);
      pickMode = 'sym';
      btn.textContent = 'পেয়ার নামে ট্যাপ / স্কিপ';
      sendTick();
    } else if (pickMode === 'sym') {
      symSelector = buildSelector(e.target);
      GM_setValue(SYM_KEY, symSelector);
      pickMode = '';
      btn.textContent = 'Pulse ●';
      sendTick();
    }
  }, true);

  setInterval(sendTick, 900);
})();
        """.trimIndent()
    }
}
