// Outils partagés par la télé et le téléphone.
const esc = (s) => String(s ?? "").replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
const plural = (n, word) => `${n} ${word}${n > 1 ? "s" : ""}`;

/* ---- Avatars : les fournitures de la trousse ---- */
const face = (x, y, s = 1) => `<g transform="translate(${x} ${y}) scale(${s})">
  <g class="oeil"><circle cx="-9" r="6.5" fill="#fff"/><circle cx="9" r="6.5" fill="#fff"/>
    <g class="pupilles" fill="#1B2559"><circle cx="-8" cy="1" r="3.2"/><circle cx="8" cy="1" r="3.2"/></g></g>
  <g fill="none" stroke="#1B2559" stroke-width="2.6" stroke-linecap="round">
    <path class="b-ok" d="M-6 11q6 5 12 0"/><path class="b-peur" d="M-7 14q3.5-5 7 0t7 0"/></g>
  <path class="b-rit" d="M-8 10h16q-1 10-8 10t-8-10z" fill="#1B2559"/>
  <path class="goutte" d="M20-12q6 8 0 10-6-2 0-10z" fill="#5CC3F2"/></g>`;

const AVATARS = [
  ["La gomme", `<g transform="rotate(-8 50 55)"><rect x="17" y="24" width="66" height="60" rx="12" fill="#F793AE"/><path d="M17 64h66v8a12 12 0 0 1-12 12H29a12 12 0 0 1-12-12z" fill="#5B7FE8"/></g>${face(50, 44, 1.15)}`],
  ["Le crayon", `<path d="M30 34L50 4l20 30z" fill="#F6D9B0"/><path d="M43.300 14L50 4l6.700 10z" fill="#1B2559"/><path d="M30 34q5 6 10 0 5 6 10 0 5 6 10 0 5 6 10 0v48H30z" fill="#FFC93C"/><path d="M30 80h40v5H30z" fill="#A9B2C9"/><path d="M30 85h40v5a7 7 0 0 1-7 7H37a7 7 0 0 1-7-7z" fill="#F2788F"/>${face(50, 53)}`],
  ["La colle", `<rect x="35" y="8" width="30" height="24" rx="5" fill="#fff"/><rect x="27" y="26" width="46" height="66" rx="8" fill="#F2A71B"/><path d="M27 70h46v14a8 8 0 0 1-8 8H35a8 8 0 0 1-8-8z" fill="#D9443B"/>${face(50, 46)}`],
  ["Le taille-crayon", `<path d="M16 34q34-16 68 0l-5 50q-29 10-58 0z" fill="#3FB68B"/><ellipse cx="50" cy="32" rx="20" ry="7" fill="#1E7F5E"/><path d="M62 28q14-20 24-8-8 0-10 8t-14 0z" fill="#F6D9B0"/>${face(50, 56, 1.15)}`],
  ["La règle", `<rect x="29" y="4" width="42" height="92" rx="5" fill="#F9E27D"/><path d="M29 14h10M29 24h15M29 34h10M29 44h15M29 54h10M29 64h15M29 74h10M29 84h15" stroke="#8A6D12" stroke-width="2.500"/>${face(52, 46, .95)}`],
  ["L'équerre", `<path d="M14 88V16q0-8 6-3l68 68q6 7-3 7z" fill="#7CCBF0"/><path d="M24 80v-8h8v8z" fill="#2A3A9C"/>${face(39, 58)}`],
  ["Les ciseaux", `<path d="M44 52L30 6q10 4 16 20l10 26zM56 52L70 6q-10 4-16 20L44 52z" fill="#B9C3DA"/><circle cx="30" cy="80" r="11" fill="none" stroke="#E4572E" stroke-width="8"/><circle cx="70" cy="80" r="11" fill="none" stroke="#E4572E" stroke-width="8"/><circle cx="50" cy="57" r="22" fill="#F2714B"/>${face(50, 53)}`],
  ["Le quatre couleurs", `<path d="M44 84h12l-6 14z" fill="#A9B2C9"/><rect x="33" y="4" width="7" height="16" rx="3" fill="#D9443B"/><rect x="42" y="4" width="7" height="16" rx="3" fill="#2A3A9C"/><rect x="51" y="4" width="7" height="16" rx="3" fill="#3FB68B"/><rect x="60" y="4" width="7" height="16" rx="3" fill="#1B2559"/><path d="M29 16h42v44H29z" fill="#fff"/><path d="M29 58h42l-10 28H39z" fill="#4C8DF0"/>${face(50, 38)}`],
  ["Le cahier", `<rect x="18" y="10" width="64" height="80" rx="5" fill="#8E5CC9"/><path d="M18 15a5 5 0 0 1 5-5h7v80h-7a5 5 0 0 1-5-5z" fill="#6A3DA6"/><rect x="40" y="18" width="34" height="14" rx="2" fill="#fff"/>${face(56, 54, 1.05)}`],
  ["La trousse", `<path d="M8 46q0-18 18-18h48q18 0 18 18v22q0 16-16 16H24Q8 84 8 68z" fill="#E8518D"/><path d="M12 38h76" stroke="#fff" stroke-width="3" stroke-dasharray="4 3"/><path d="M84 36l10 10" stroke="#FFC93C" stroke-width="5" stroke-linecap="round"/>${face(50, 56, 1.15)}`],
];
const avatar = (i) => `<svg class="av" viewBox="0 0 100 100" aria-hidden="true">${AVATARS[i][1]}</svg>`;

const REACTIONS = { rire: "Ha ha !", bravo: "Bravo !", menteur: "Menteur !", doute: "Ça existe, ça ?" };

/* ---- Mise à jour douce : ne recrée pas ce qui n'a pas changé ---- */
function morph(el, html) {
  const t = document.createElement("template");
  t.innerHTML = html;
  syncChildren(el, t.content);
}
function syncChildren(from, to) {
  const a = [...from.childNodes], b = [...to.childNodes];
  b.forEach((n, i) => {
    const o = a[i];
    if (!o) from.append(n);
    else if (o.nodeType !== n.nodeType || o.nodeName !== n.nodeName || o.dataset?.k !== n.dataset?.k) o.replaceWith(n);
    else if (n.nodeType === 3) { if (o.data !== n.data) o.data = n.data; }
    else if (n.nodeType === 1) {
      for (const { name } of [...o.attributes]) if (!n.hasAttribute(name)) o.removeAttribute(name);
      for (const { name, value } of n.attributes) if (o.getAttribute(name) !== value) o.setAttribute(name, value);
      syncChildren(o, n);
    }
  });
  a.slice(b.length).forEach((n) => n.remove());
}

/* ---- Connexion, avec reprise automatique ---- */
function connect(hello, onMessage, onLink) {
  let ws, retry;
  const open = () => {
    clearTimeout(retry);
    const mine = ws = new WebSocket(`ws://${location.host}/ws`);
    mine.onopen = () => { mine.send(JSON.stringify(hello())); onLink(true); };
    mine.onmessage = (e) => mine === ws && onMessage(JSON.parse(e.data));
    mine.onclose = () => { if (mine === ws) { onLink(false); retry = setTimeout(open, 1000); } };
  };
  open();
  // Le téléphone sort de veille : on n'attend pas le prochain essai.
  document.addEventListener("visibilitychange", () => {
    if (!document.hidden && ws.readyState > 1) open();
  });
  return (msg) => { if (ws.readyState !== 1) return false; ws.send(JSON.stringify(msg)); return true; };
}

/* ---- Chrono : l'heure du serveur, recalée à chaque message ---- */
const clock = { end: 0, set(ms) { if (ms != null) this.end = performance.now() + ms; }, get left() { return Math.max(0, this.end - performance.now()); } };
const mmss = (ms) => { const s = Math.ceil(ms / 1000); return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, "0")}`; };

/** Classement avec ex æquo. */
const ranking = (players) => {
  const sorted = [...players].sort((a, b) => b.score - a.score);
  return sorted.map((p) => ({ ...p, rank: 1 + sorted.filter((q) => q.score > p.score).length }));
};
const STATUS = { UNIQUE: "", SHARED: "en double", REFUSED: "refusé", WRONG_LETTER: "mauvaise lettre", EMPTY: "" };
