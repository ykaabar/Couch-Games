const $ = (id) => document.getElementById(id);
const app = $("app");
const store = {
  get(k) { try { return localStorage.getItem("petitbac." + k); } catch { return null; } },
  set(k, v) { try { localStorage.setItem("petitbac." + k, v); } catch { /* navigation privée */ } },
};
let S = null, screenKey = "", alertTimer, saveTimer, flushed = false;
let boardOpen = false;
let pick = Number(store.get("avatar") ?? Math.floor(Math.random() * AVATARS.length));

const me = () => S.players.find((p) => p.id === S.you?.id);
const isHost = () => S.you && S.you.id === S.hostId;
const buzz = (p) => navigator.vibrate?.(p);

/* Même règle que Words.startsWith côté serveur, juste pour aider pendant la saisie. */
const norm = (s) => s.trim().toLowerCase().normalize("NFD").replace(/\p{Mn}/gu, "").replace(/œ/g, "oe").replace(/æ/g, "ae").replace(/’/g, "'").replace(/\s+/g, " ");
const startsWith = (raw, letter) => {
  const w = norm(raw), l = letter.toLowerCase();
  return [w, w.replace(/^(?:l'|(?:le|la|les|un|une|des)\s+)/, "")].some((x) => x.match(/[\p{L}\p{N}]/u)?.[0] === l);
};

const reactionBar = () => `<div class="reactions" role="group" aria-label="Réagir sur la télé">${Object.entries(REACTIONS).map(([k, t]) => `<button data-do="react" data-v="${k}">${t}</button>`).join("")}</div>`;
const choice = (what, values, current) => `<div class="choix" role="group">${values.map(([v, t]) => `<button data-do="set" data-what="${what}" data-v="${v}" aria-pressed="${v === current}">${t}</button>`).join("")}</div>`;
const look = (title, text, extra = "") => `<div class="regarde"><div class="tete">${avatar(me().avatar)}</div><h2>${title}</h2><p>${text}</p></div>${extra}`;
const hostNext = (t) => (isHost() ? `<button class="fort plein" data-do="next">${t}</button>` : "");

const screens = {
  JOIN() {
    const taken = S.players.filter((p) => p.connected).map((p) => p.avatar);
    if (taken.includes(pick)) pick = AVATARS.findIndex((_, i) => !taken.includes(i));
    if (pick < 0) return `<h1>Le petit bac</h1><p>La partie est complète : 10 joueurs maximum.</p>`;
    // Les habitués pas encore installés, les plus récents d'abord.
    const here = S.players.filter((p) => p.connected).map((p) => norm(p.name));
    const known = [...S.leaderboard].sort((a, b) => b.lastPlayed - a.lastPlayed).filter((r) => !here.includes(norm(r.name))).slice(0, 12);
    return `<h1>Le petit bac</h1>${known.length ? `<h3 class="qui">Tu as déjà joué ?</h3><div class="choix habitues" role="group">${known.map((r) =>
      `<button data-do="known" data-v="${esc(r.name)}" data-avatar="${r.avatar}"><span class="tete">${avatar(r.avatar)}</span>${esc(r.name)}</button>`).join("")}</div>` : ""}
      <label for="nom">Ton prénom</label>
      <input type="text" id="nom" maxlength="14" autocomplete="given-name" enterkeyhint="go" value="${esc(store.get("name") ?? "")}">
      <fieldset class="avatars"><legend>Ton personnage</legend>${AVATARS.map(([n], i) => `<button data-do="pick" data-v="${i}" aria-label="${n}" aria-pressed="${i === pick}" ${taken.includes(i) ? "disabled" : ""}>${avatar(i)}</button>`).join("")}</fieldset>
      <button class="fort plein" data-do="join">Rejoindre la partie</button>`;
  },
  LOBBY() {
    const s = S.settings, ready = S.players.filter((p) => p.connected).length >= 2;
    const head = `<div class="moi"><div class="tete">${avatar(me().avatar)}</div><h1>${esc(me().name)}</h1></div>${reactionBar()}`;
    const leave = `${leaderboard()}<button class="lien plein" data-do="leave">Quitter la partie</button>`;
    if (!isHost()) return `${head}<p>Tu es installé. <b>${esc(S.players.find((p) => p.id === S.hostId)?.name)}</b> choisit les réglages et lance la partie.</p>
      <h3>Les catégories</h3><p>${s.categories.map(esc).join(", ")}</p>${leave}`;
    const all = [...S.library, ...s.categories.filter((c) => !S.library.includes(c))];
    return `${head}<p class="info">C'est toi qui règles la partie.</p>
      <h3>Nombre de manches</h3>${choice("rounds", [[3, "3"], [5, "5"], [8, "8"], [10, "10"]], s.rounds)}
      <h3>Temps par manche</h3>${choice("seconds", [[60, "1 min"], [90, "1 min 30"], [120, "2 min"], [180, "3 min"]], s.seconds)}
      <h3>Lettres</h3>${choice("hardLetters", [[false, "Faciles"], [true, "Avec K, Q, U, W, X, Y, Z"]], s.hardLetters)}
      <h3>Catégories : ${s.categories.length} choisies, de 3 à 8</h3>
      <div class="choix" role="group">${all.map((c) => `<button data-do="cat" data-v="${esc(c)}" aria-pressed="${s.categories.includes(c)}">${esc(c)}</button>`).join("")}</div>
      <div class="ajout"><div><label for="perso">Ta propre catégorie</label><input type="text" id="perso" maxlength="28" enterkeyhint="done"></div><button data-do="addcat">Ajouter</button></div>
      <button class="fort plein" data-do="next" ${ready ? "" : "disabled"}>${ready ? "Lancer la partie" : "Il manque un joueur"}</button>${leave}`;
  },
  DRAW: () => look("Regarde la télé", "La lettre arrive…"),
  WRITE: () => `<div class="entete" id="entete"><span class="plume">${S.letter}</span><span id="etat"></span><b id="chrono"></b></div>
    <div class="copie">${S.settings.categories.map((c, i) => `<div class="case" id="case${i}"><span class="coche" aria-hidden="true"></span><label for="r${i}">${esc(c)}</label>
      <input type="text" id="r${i}" data-cat="${esc(c)}" maxlength="40" autocomplete="off" autocorrect="off" autocapitalize="sentences" spellcheck="false" enterkeyhint="next" aria-describedby="a${i}" value="${esc(S.you.answers[c])}"><p class="aide" id="a${i}"></p></div>`).join("")}</div>
    <button class="fort plein" id="stop" data-do="stop">Stop !</button>
    <button class="plein" id="bloque" data-do="stuck"></button>`,
  REVIEW() {
    const r = S.review, p = me();
    const blank = r.answers.filter((a) => !a.text).map((a) => (a.playerId === p.id ? "toi" : esc(S.players.find((x) => x.id === a.playerId).name))).join(", ");
    return `<h2>${esc(r.category)} en ${S.letter}</h2><ul class="reponses">${r.answers.filter((a) => a.text).map((a) => {
      const who = S.players.find((x) => x.id === a.playerId), mine = a.playerId === p.id, on = S.you.contested.includes(a.playerId);
      const bad = a.status === "REFUSED" || a.status === "WRONG_LETTER";
      const can = !mine && a.status !== "WRONG_LETTER";
      const note = [mine ? "Toi" : esc(who.name), STATUS[a.status]].filter(Boolean).join(", ");
      return `<li class="${bad ? "raye" : ""}"><span class="pts">${a.points}</span><span class="txt"><b>${esc(a.text)}</b><small>${note}</small></span>
        ${can ? `<button data-do="contest" data-v="${a.playerId}" aria-pressed="${on}" aria-label="Contester la réponse de ${esc(who.name)}">${on ? "Contesté" : "Contester"}</button>` : ""}</li>`;
    }).join("")}</ul>${blank ? `<p class="info">Rien trouvé : ${blank}.</p>` : ""}<div class="bas"><button class="fort ${p.ready ? "actif" : ""}" data-do="ready" aria-pressed="${p.ready}">${p.ready ? "Validé, on attend les autres" : "C'est bon pour moi"}</button>
      ${isHost() ? `<button data-do="next">Passer sans attendre</button>` : ""}</div>${reactionBar()}`;
  },
  SCORES() {
    const r = ranking(S.players).find((p) => p.id === S.you.id), last = S.round >= S.settings.rounds;
    return look(`+${r.roundPoints} points`, `Total : ${r.score} points, ${r.rank === 1 ? "1re place" : r.rank + "e place"}.`,
      hostNext(last ? "Voir le classement final" : "Manche suivante") + reactionBar() + (isHost() && !last ? `<button class="lien plein" data-do="abandon">Arrêter la partie</button>` : ""));
  },
  END() {
    const r = ranking(S.players).find((p) => p.id === S.you.id);
    return look(r.rank === 1 ? "Premier prix !" : `${r.rank}e place`, `${r.score} points.`, hostNext("Rejouer") + reactionBar() + leaderboard());
  },
};

function leaderboard() {
  if (!S.leaderboard?.length) return "";
  const edit = isHost() && S.phase === "LOBBY";
  return `<button class="plein classement" data-do="board" aria-expanded="${boardOpen}">${boardOpen ? "Masquer" : "Voir"} le classement général</button>${boardOpen ? `<ol class="reponses">${S.leaderboard.map((r) =>
    `<li><span class="pts">${r.rank}</span><span class="tete">${avatar(r.avatar)}</span><span class="txt"><b>${esc(r.name)}</b><small>${plural(r.wins, "victoire")} en ${plural(r.games, "partie")}, ${r.points} points</small></span>
      ${edit ? `<button data-do="forget" data-v="${esc(r.name)}" aria-label="Retirer ${esc(r.name)} du classement">Retirer</button>` : ""}</li>`).join("")}</ol>` : ""}`;
}

function screenName() {
  if (!S.you) return "JOIN";
  return S.phase === "WRITING" || S.phase === "STOPPING" ? "WRITE" : S.phase;
}

function paint() {
  const name = screenName(), key = [name, S.round, S.review?.index].join();
  const html = screens[name]();
  if (key !== screenKey) {
    screenKey = key;
    app.innerHTML = html;
    scrollTo(0, 0);
    flushed = false;
    if (name === "WRITE") { buzz(80); checkCells(); $("r0").focus(); }
  } else if (name !== "WRITE") morph(app, html);
  app.classList.toggle("content", name === "END" && ranking(S.players)[0].score === me()?.score);
  frame();
}

/* ---- Saisie ---- */
const inputs = () => [...app.querySelectorAll("[data-cat]")];
function save() {
  clearTimeout(saveTimer);
  if (!inputs().length) return;
  send({ type: "answers", round: S.round, answers: Object.fromEntries(inputs().map((i) => [i.dataset.cat, i.value])) });
}
function checkCells() {
  let done = 0;
  inputs().forEach((inp, i) => {
    const empty = !inp.value.trim(), good = !empty && startsWith(inp.value, S.letter);
    if (good) done++;
    $("case" + i).classList.toggle("faux", !empty && !good);
    $("case" + i).querySelector(".coche").textContent = good ? "ok" : "";
    $("a" + i).textContent = empty || good ? "" : `Il faut un mot en ${S.letter}.`;
  });
  const stop = $("stop"), left = inputs().length - done;
  stop.disabled = left > 0 || S.phase !== "WRITING";
  const { stuck } = me(), present = S.players.filter((p) => p.connected);
  $("bloque").hidden = S.phase !== "WRITING" || !left;
  $("bloque").setAttribute("aria-pressed", stuck);
  $("bloque").textContent = stuck ? `J'ai une idée, je continue (${present.filter((p) => p.stuck).length} sur ${present.length} bloqués)` : "Je suis bloqué";
  stop.textContent = S.phase === "STOPPING" ? "Quelqu'un a dit stop" : left ? `Encore ${plural(left, "case")} avant le stop` : "Stop !";
}
function frame() {
  if (!S || screenName() !== "WRITE") return;
  const ms = clock.left;
  $("chrono").textContent = mmss(ms);
  $("entete").classList.toggle("presse", ms <= 10_000);
  $("etat").textContent = S.phase === "STOPPING" ? (S.stopperId === S.you.id ? "Tu as dit stop !" : "Stop, finis vite !") : "";
  if (ms <= 0 && !flushed) {
    flushed = true; save();
    inputs().forEach((i) => (i.readOnly = true));
  }
}
setInterval(frame, 200);

app.addEventListener("input", (e) => {
  if (!e.target.dataset.cat) return;
  checkCells();
  clearTimeout(saveTimer);
  saveTimer = setTimeout(save, 200);
});
app.addEventListener("keydown", (e) => {
  if (e.key !== "Enter" || e.target.tagName !== "INPUT") return;
  e.preventDefault();
  if (e.target.id === "nom") actions.join();
  else if (e.target.id === "perso") actions.addcat();
  else { const all = inputs(), n = all[all.indexOf(e.target) + 1]; n ? n.focus() : e.target.blur(); }
});

/* ---- Boutons ---- */
const setCats = (categories) => send({ type: "settings", categories });
const actions = {
  pick(b) { pick = Number(b.dataset.v); paint(); },
  known(b) {
    $("nom").value = b.dataset.v;
    const a = Number(b.dataset.avatar);
    if (!S.players.some((p) => p.connected && p.avatar === a)) pick = a;
    paint();
    app.querySelector("[data-do=join]").focus();
  },
  board() { boardOpen = !boardOpen; paint(); },
  forget(b) { if (confirm(`Retirer ${b.dataset.v} du classement ? Ses victoires et ses points seront effacés.`)) send({ type: "forget", name: b.dataset.v }); },
  join() {
    const name = $("nom").value.trim();
    if (!name) { $("nom").focus(); return say("Écris ton prénom pour entrer."); }
    store.set("name", name); store.set("avatar", pick);
    send({ type: "join", name, avatar: pick });
  },
  leave() { store.set("token", ""); send({ type: "leave" }); },
  react(b) { send({ type: "react", reaction: b.dataset.v }); },
  set(b) { send({ type: "settings", [b.dataset.what]: JSON.parse(b.dataset.v) }); },
  cat(b) {
    const c = b.dataset.v, cur = S.settings.categories;
    setCats(cur.includes(c) ? cur.filter((x) => x !== c) : [...cur, c]);
  },
  addcat() {
    const c = $("perso").value.trim();
    if (!c) return $("perso").focus();
    if (S.settings.categories.length >= 8) return say("8 catégories maximum : retires-en une d'abord.");
    setCats([...S.settings.categories, c]); $("perso").value = "";
  },
  next() { send({ type: "next", phase: S.phase, index: S.review?.index ?? 0 }); },
  abandon() { if (confirm("Arrêter la partie ? Les points seront perdus.")) send({ type: "lobby" }); },
  stuck() { save(); send({ type: "stuck", on: !me().stuck }); },
  stop() { save(); send({ type: "stop" }); },
  contest(b) { send({ type: "contest", target: b.dataset.v, on: b.getAttribute("aria-pressed") !== "true" }); },
  ready() { send({ type: "ready", on: !me().ready }); },
};
app.addEventListener("click", (e) => {
  const b = e.target.closest("[data-do]");
  if (b && !b.disabled) actions[b.dataset.do](b);
});

function say(t, stay) {
  clearTimeout(alertTimer);
  $("alerte").textContent = t;
  if (!stay) alertTimer = setTimeout(() => ($("alerte").textContent = ""), 3500);
}

const send = connect(() => ({ type: "hello", role: "phone", token: store.get("token") }), (m) => {
  if (m.type === "error") return say(m.message);
  const before = S;
  S = m;
  clock.set(m.remainingMs);
  if (m.you) store.set("token", m.you.token);
  if (before?.phase === "WRITING" && m.phase === "STOPPING") buzz([200, 80, 200]);
  paint();
  if (screenName() === "WRITE") {
    checkCells();
    // Ce qui a été tapé pendant une coupure repart vers la télé.
    if (!m.remainingMs || inputs().some((i) => i.value.trim() !== (m.you.answers[i.dataset.cat] ?? "")) ) { clearTimeout(saveTimer); saveTimer = setTimeout(save, 200); }
  }
}, (up) => (up ? say("") : say("Connexion perdue, on réessaie…", true)));
