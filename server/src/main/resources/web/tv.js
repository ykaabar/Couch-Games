const $ = (id) => document.getElementById(id);
let S = null, screenKey = "", linked = true, alertTimer;
let showBoard = false; // salon : règles et classement en alternance
const reactions = {}; // id → { seq, until }

/* ---- Sons, fabriqués sur place ---- */
let audio;
function beep(freq, ms = 90, type = "triangle", vol = .15, delay = 0) {
  try {
    audio ??= new AudioContext();
    const t = audio.currentTime + delay, o = audio.createOscillator(), g = audio.createGain();
    o.type = type; o.frequency.value = freq;
    g.gain.setValueAtTime(vol, t); g.gain.exponentialRampToValueAtTime(.001, t + ms / 1000);
    o.connect(g).connect(audio.destination); o.start(t); o.stop(t + ms / 1000);
  } catch { /* pas de son, tant pis */ }
}
const jingle = (...notes) => notes.forEach((f, i) => beep(f, 260, "triangle", .15, i * .12));

const byId = (id) => S.players.find((p) => p.id === id);
const bubble = (p) => (reactions[p.id]?.until > Date.now() ? `<div class="bulle">${REACTIONS[p.reaction]}</div>` : "");
const circle = `<svg viewBox="0 0 100 100" aria-hidden="true"><path d="M62 7C35 1 8 20 8 50s22 44 46 42 42-24 38-50S66 6 44 10"/></svg>`;
const nextLabel = (t, wait) => `<p class="suite ${wait ? "attend" : ""}">${t}</p>`;

const screens = {
  LOBBY() {
    const n = S.players.filter((p) => p.connected).length, s = S.settings;
    const qr = S.url
      ? `<div class="qr"><img src="/qr.svg?u=${encodeURIComponent(S.url)}" alt="QR code pour rejoindre"><b>Scanne pour jouer</b><span>${esc(S.url.replace("http://", ""))}</span></div>`
      : `<div class="qr"><b>Pas de Wi-Fi</b><span>Connecte la télé au Wi-Fi<br>pour afficher le QR code.</span></div>`;
    return `<section class="salon"><div><h1>Le petit bac</h1>${showBoard && S.leaderboard.length ? topFive() : `<div data-k="regles">
      <p class="consignes">Le premier qui a tout rempli crie stop.<br>Mot unique : 10 points. Doublon : 5 points.</p>
      <p class="reglages">${plural(s.rounds, "manche")} de ${mmss(s.seconds * 1000)}${s.hardLetters ? ", lettres corsées comprises" : ""}<br>${s.categories.map(esc).join(", ")}</p></div>`}</div>${qr}</section>
      ${n < 2 ? nextLabel(n ? "Il manque un joueur" : "Il faut au moins 2 joueurs", true) : nextLabel("OK pour lancer la partie")}`;
  },
  DRAW: () => `<section class="tirage"><p>Manche ${S.round} sur ${S.settings.rounds}</p><div class="lettre plume" id="tirage">${circle}<span></span></div><p id="annonce">&nbsp;</p></section>`,
  WRITING: () => `<section class="ecriture"><div class="lettre">${circle}<span>${S.letter}</span></div>
      <div><p>Manche ${S.round} sur ${S.settings.rounds}</p><p class="chrono" id="chrono"></p>
      <ul class="cases">${S.settings.categories.map((c) => `<li>${esc(c)}</li>`).join("")}</ul></div></section>`,
  STOPPING: () => `<section class="ecriture"><div class="lettre">${circle}<span>${S.letter}</span></div>
      <div><p class="crie">Stop !</p><p>${esc(byId(S.stopperId)?.name ?? "Quelqu'un")} a tout rempli. Finissez vite !</p><p class="chrono presse" id="chrono"></p></div></section>`,
  REVIEW() {
    const r = S.review, h = Math.min(7, 39 / r.answers.length);
    const waiting = S.players.filter((p) => p.connected && !p.ready).length;
    return `<section class="correction"><h2><span>${esc(r.category)} en ${S.letter}</span><small>Catégorie ${r.index + 1} sur ${S.settings.categories.length}</small></h2>
      <ul class="lignes" style="--h:${h}rem">${r.answers.map((a, i) => {
        const p = byId(a.playerId);
        const bad = a.status === "REFUSED" || a.status === "WRONG_LETTER";
        const note = STATUS[a.status] || (a.against ? `${plural(a.against, "contestation")}` : "");
        return `<li class="ligne ${p.connected ? "" : "absent"} ${a.status === "UNIQUE" ? "content" : a.against ? "peur" : ""}" style="--i:${i}">
          <span class="points">${a.points}</span><div class="qui"><div class="tete">${avatar(p.avatar)}</div><span class="nom">${esc(p.name)}</span></div>
          <span class="mot ${a.text ? "" : "vide"} ${bad ? "raye" : ""}">${a.text ? esc(a.text) : "rien trouvé"}</span><span class="note">${note}</span>
          ${p.ready ? `<span class="vu">c'est bon</span>` : ""}${bubble(p)}</li>`;
      }).join("")}</ul></section>${nextLabel(waiting ? `${waiting} encore à valider, OK pour passer` : "On continue !", true)}`;
  },
  SCORES: () => board(`Bulletin de la manche ${S.round}`, S.round >= S.settings.rounds ? "OK pour le classement final" : "OK pour la manche suivante"),
  END() {
    const w = ranking(S.players).filter((p) => p.rank === 1).map((p) => esc(p.name));
    return board(w.length > 1 ? `Égalité : ${w.join(" et ")} !` : `${w[0] ?? "Personne"}, premier prix !`, "OK pour rejouer");
  },
};
const topFive = () => `<div class="palmares" data-k="palmares"><h2>Classement général</h2><ol>${S.leaderboard.slice(0, 5).map((r) =>
  `<li><span class="rang">${r.rank}</span><span class="tete">${avatar(r.avatar)}</span><span class="nom">${esc(r.name)}</span><span class="vic">${plural(r.wins, "victoire")}</span><span class="pts">${r.points} pts</span></li>`).join("")}</ol></div>`;
function board(title, next) {
  const list = ranking(S.players), h = Math.min(6.5, 39 / list.length);
  return `<section class="bulletin"><h2>${title}</h2><ul class="lignes" style="--h:${h}rem">${list.map((p, i) =>
    `<li class="ligne ${p.rank === 1 ? "premier content" : ""} ${p.connected ? "" : "absent"}" style="--i:${list.length - 1 - i}"><span class="points">${p.rank}${p.rank === 1 ? "er" : "e"}</span>
      <div class="qui"><div class="tete">${avatar(p.avatar)}</div><span class="nom">${esc(p.name)}</span></div>
      <span class="total">${p.score} pts</span><span class="gain">${S.phase === "SCORES" ? `+${p.roundPoints}` : ""}</span>${bubble(p)}</li>`).join("")}</ul></section>${nextLabel(next)}`;
}

function table() {
  const { phase } = S;
  if (["REVIEW", "SCORES", "END"].includes(phase)) return "";
  const total = S.settings.categories.length;
  return S.players.map((p) => {
    const info = !p.connected ? "hors ligne" : phase === "LOBBY" ? (p.id === S.hostId ? "hôte" : "") : phase === "DRAW" ? "" : p.filled === total ? "terminé !" : p.stuck && phase === "WRITING" ? "bloqué !" : `${p.filled} sur ${total}`;
    const mood = phase === "WRITING" ? (p.stuck ? "peur" : "ecrit") : phase === "STOPPING" ? (p.filled === total ? "content" : "peur") : "";
    return `<div class="place ${mood} ${p.connected ? "" : "absent"}" data-k="${p.id}">${bubble(p)}<div class="tete">${avatar(p.avatar)}</div><div class="nom">${esc(p.name)}</div><div class="info">${info}</div></div>`;
  }).join("");
}

function paint() {
  if (!S) return;
  const key = [S.phase, S.round, S.review?.index].join();
  if (key !== screenKey) {
    screenKey = key;
    $("feuille").innerHTML = "";
    morph($("feuille"), screens[S.phase]());
    morph($("table"), table());
    enter();
  } else if (S.phase !== "DRAW") {
    morph($("feuille"), screens[S.phase]());
    morph($("table"), table());
  } else morph($("table"), table());
  frame();
}

function enter() {
  if (S.phase === "DRAW") spin();
  if (S.phase === "WRITING") jingle(523, 784);
  if (S.phase === "STOPPING") { beep(180, 500, "sawtooth", .2); beep(135, 700, "sawtooth", .2, .15); }
  if (S.phase === "REVIEW") beep(660, 120);
  if (S.phase === "END") { jingle(523, 659, 784, 1047); confetti(); }
}

/** La lettre défile, ralentit, puis se fait entourer en rouge. */
function spin() {
  const box = $("tirage"), span = box.querySelector("span"), key = screenKey, letters = "ABCDEFGHIJKLMNOPRSTUV";
  const settleAt = performance.now() + Math.max(0, clock.left - 1700);
  let wait = 60, last = "";
  const step = () => {
    if (screenKey !== key) return;
    if (performance.now() >= settleAt) {
      span.textContent = S.letter; box.classList.add("posee");
      $("annonce").textContent = `Des mots en ${S.letter} !`;
      return jingle(784, 1047);
    }
    let l; do l = letters[Math.floor(Math.random() * letters.length)]; while (l === last);
    span.textContent = last = l; beep(420, 35, "square", .04);
    setTimeout(step, wait *= 1.1);
  };
  step();
}

function confetti() {
  const colors = ["#FFE14D", "#F793AE", "#7CCBF0", "#3FB68B", "#CC1F3A"];
  $("effets").innerHTML = Array.from({ length: 50 }, (_, i) =>
    `<i style="left:${Math.random() * 100}%;background:${colors[i % 5]};--dx:${Math.random() * 16 - 8}rem;--r:${Math.random() * 1400 - 700}deg;animation-duration:${2 + Math.random() * 2}s;animation-delay:${Math.random() * 1.5}s"></i>`).join("");
  setTimeout(() => ($("effets").innerHTML = ""), 6000);
}

let lastSec = -1;
function frame() {
  const el = $("chrono");
  if (!el) return;
  const sec = Math.ceil(clock.left / 1000);
  el.textContent = S.phase === "STOPPING" ? sec : mmss(clock.left);
  el.classList.toggle("presse", sec <= 10);
  if (sec !== lastSec) { lastSec = sec; if (sec <= 10 && sec > 0) beep(sec <= 3 ? 990 : 740, 70); }
}
setInterval(frame, 200);
setInterval(() => { if (S?.phase === "LOBBY") { showBoard = !showBoard; paint(); } }, 10_000);

function alertText(t, ms) {
  clearTimeout(alertTimer);
  $("alerte").textContent = t;
  if (ms) alertTimer = setTimeout(() => ($("alerte").textContent = ""), ms);
}

const send = connect(() => ({ type: "hello", role: "tv" }), (m) => {
  if (m.type === "error") return alertText(m.message, 3000);
  const before = S;
  S = m;
  if (before?.phase === "END" && m.phase === "LOBBY") showBoard = true;
  clock.set(m.remainingMs);
  for (const p of m.players) {
    const r = (reactions[p.id] ??= { seq: before ? 0 : p.reactionSeq, until: 0 });
    if (p.reactionSeq > r.seq) { r.seq = p.reactionSeq; r.until = Date.now() + 2500; beep(880, 80); setTimeout(paint, 2600); }
  }
  if (before?.phase === "LOBBY" && m.players.length > before.players.length) jingle(587, 880);
  paint();
}, (up) => {
  if (up && !linked) alertText(""); // la connexion est revenue
  if (!up) alertText("Connexion perdue, on réessaie…");
  linked = up;
});

/* La télécommande : OK fait avancer. Appelé aussi par l'appli Android. */
let lastOk = 0;
window.ok = () => {
  if (Date.now() - lastOk < 700) return;
  lastOk = Date.now(); audio?.resume(); send({ type: "ok" });
};
addEventListener("keydown", (e) => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); ok(); } });
