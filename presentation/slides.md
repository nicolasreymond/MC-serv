---
marp: true
size: 16:9
paginate: true
title: MC-serv
footer: MC-serv · DAI PW2 · HEIG-VD
style: |
  @import url('https://fonts.googleapis.com/css2?family=Fraunces:wght@500;600&family=Inter:wght@400;500;600&family=JetBrains+Mono:wght@400;500&display=swap');
  :root {
    --bg: #f4f1ea;
    --ink: #1f2b22;
    --muted: #5d6b5f;
    --moss: #3f5e3c;
    --fern: #7d9a5f;
    --bark: #8a6a4a;
    --err: #a64b3a;
    --card: #e8e3d6;
  }
  section {
    background: var(--bg);
    color: var(--ink);
    font-family: 'Inter', system-ui, sans-serif;
    font-size: 22px;
    padding: 48px 60px 56px;
    justify-content: flex-start;
  }
  h1, h2 {
    font-family: 'Fraunces', Georgia, serif;
    color: var(--moss);
    font-weight: 600;
    margin: 0 0 8px;
  }
  h1 { font-size: 46px; }
  h2 { font-size: 38px; }
  h3 {
    font-size: 17px;
    text-transform: uppercase;
    letter-spacing: .08em;
    color: var(--bark);
    margin: 0 0 6px;
  }
  p, li { line-height: 1.38; margin: 0; }
  strong { color: var(--moss); }
  code {
    font-family: 'JetBrains Mono', monospace;
    background: #dcd5c4;
    color: var(--ink);
    border-radius: 4px;
    padding: 1px 5px;
    font-size: .84em;
  }
  .lead { color: var(--muted); font-size: 20px; margin: 0 0 14px; }
  .flow { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin: 4px 0 18px; font-size: 16px; }
  .flow span.step { background: var(--card); border-radius: 999px; padding: 5px 13px; }
  .flow span.pill { background: var(--moss); color: #f4f1ea; border-radius: 999px; padding: 5px 13px; font-family: 'JetBrains Mono', monospace; font-size: 15px; }
  .flow span.to { color: var(--fern); font-weight: 600; }
  .cards { display: grid; grid-template-columns: 1fr 1fr; gap: 15px; }
  .card { background: var(--card); border-left: 4px solid var(--fern); border-radius: 8px; padding: 14px 18px; }
  .card.warn { border-left-color: var(--bark); }
  .card p { font-size: 18px; }
  .cols { display: grid; grid-template-columns: 1.05fr .95fr; gap: 22px; align-items: stretch; margin-top: 6px; }
  .panel { background: var(--card); border-radius: 8px; padding: 12px 14px 10px; border-top: 4px solid var(--fern); }
  .panel.err { border-top-color: var(--err); }
  .panel h3 { margin-bottom: 6px; }
  .panel.err h3 { color: var(--err); }
  .panel svg { width: 100%; height: auto; display: block; }
  .note { margin-top: 12px; font-size: 16px; color: var(--muted); }
  footer { color: var(--muted); font-size: 14px; }
  section::after { color: var(--muted); font-size: 14px; }

---

# MC-serv : protocole et choix

<p class="lead">Banque partagée d'images BMP 24 bits — transformations <code>mosaic</code> et <code>split</code> de MC-cli calculées à la demande côté serveur.</p>

<div class="flow">
<span class="pill">LIST</span>
<span class="pill">UPLOAD</span>
<span class="pill">DOWNLOAD</span>
<span class="pill">REMOVE</span>
<span class="pill">MOSAIC</span>
<span class="pill">SPLIT</span>
<span class="step">TCP · port <code>7000</code> (<code>-p</code>) · sans session</span>
</div>

<div class="cards">
<div class="card">
<h3>Transport TCP &amp; sans état</h3>
<p><strong>TCP</strong> obligatoire : un seul octet perdu ou réordonné corrompt un BMP, et les fichiers dépassent un datagramme UDP. Pas de <code>JOIN</code> ni <code>QUIT</code> : la banque est partagée sans droits, fermer le socket suffit.</p>
</div>
<div class="card">
<h3>Framing hybride texte / binaire</h3>
<p>Commandes en <strong>UTF-8 terminées par <code>\n</code></strong>. Payloads BMP précédés de leur taille exacte en octets (un BMP peut contenir <code>\n</code>). Lecture octet par octet dans <code>FrameIO</code> — sans <code>BufferedReader</code>.</p>
</div>
<div class="card warn">
<h3>Erreurs &amp; resynchronisation</h3>
<p>Codes <code>ERROR 1</code> à <code>8</code> (nom pris, introuvable, BMP invalide, &gt; 20 Mo, nom interdit, grille invalide, commande inconnue). Sur erreur d'<code>UPLOAD</code>, le serveur <strong>draine</strong> le payload pour garder le flux synchronisé (sauf <code>ERROR 5</code> : coupure).</p>
</div>
<div class="card">
<h3>Transformations à la volée</h3>
<p>La banque garde l'image originale en mémoire : un client l'envoie une fois puis demande autant de <code>MOSAIC</code> ou <code>SPLIT</code> (≤ 1024 tuiles) qu'il veut, identiques octet pour octet à MC-cli.</p>
</div>
</div>

---

## Échanges protocole : succès et erreurs

<div class="cols">
<div class="panel">
<h3>Succès — 2 clients partagent la banque</h3>
<svg viewBox="0 0 540 370" xmlns="http://www.w3.org/2000/svg" font-family="Inter, sans-serif">
  <defs>
    <marker id="arG" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="#3f5e3c"/>
    </marker>
    <marker id="arB" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="#5d6b5f"/>
    </marker>
  </defs>
  <rect x="18" y="8" width="104" height="32" rx="6" fill="#3f5e3c"/>
  <text x="70" y="29" text-anchor="middle" fill="#f4f1ea" font-size="14" font-weight="600">Client A</text>
  <rect x="218" y="8" width="104" height="32" rx="6" fill="#1f2b22"/>
  <text x="270" y="29" text-anchor="middle" fill="#f4f1ea" font-size="14" font-weight="600">Serveur</text>
  <rect x="418" y="8" width="104" height="32" rx="6" fill="#3f5e3c"/>
  <text x="470" y="29" text-anchor="middle" fill="#f4f1ea" font-size="14" font-weight="600">Client B</text>
  <line x1="70" y1="40" x2="70" y2="358" stroke="#b9b2a1" stroke-width="2" stroke-dasharray="5,4"/>
  <line x1="270" y1="40" x2="270" y2="358" stroke="#b9b2a1" stroke-width="2" stroke-dasharray="5,4"/>
  <line x1="470" y1="40" x2="470" y2="358" stroke="#b9b2a1" stroke-width="2" stroke-dasharray="5,4"/>
  <line x1="76" y1="78" x2="262" y2="78" stroke="#3f5e3c" stroke-width="2" marker-end="url(#arG)"/>
  <text x="170" y="70" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="11.5" fill="#1f2b22">UPLOAD flowers 2516022\n</text>
  <text x="170" y="95" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="11" fill="#8a6a4a">&lt;2516022 octets BMP&gt;</text>
  <line x1="264" y1="126" x2="78" y2="126" stroke="#5d6b5f" stroke-width="2" stroke-dasharray="4,3" marker-end="url(#arB)"/>
  <text x="170" y="119" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="12" fill="#3f5e3c" font-weight="600">OK\n</text>
  <line x1="464" y1="170" x2="278" y2="170" stroke="#3f5e3c" stroke-width="2" marker-end="url(#arG)"/>
  <text x="370" y="162" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="12" fill="#1f2b22">LIST\n</text>
  <line x1="276" y1="212" x2="462" y2="212" stroke="#5d6b5f" stroke-width="2" stroke-dasharray="4,3" marker-end="url(#arB)"/>
  <text x="370" y="204" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="11.5" fill="#3f5e3c" font-weight="600">OK 1\n</text>
  <text x="370" y="228" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="11" fill="#1f2b22">flowers 1024x819\n</text>
  <line x1="464" y1="274" x2="278" y2="274" stroke="#3f5e3c" stroke-width="2" marker-end="url(#arG)"/>
  <text x="370" y="266" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="11.5" fill="#1f2b22">MOSAIC flowers 16 20\n</text>
  <line x1="276" y1="320" x2="462" y2="320" stroke="#5d6b5f" stroke-width="2" stroke-dasharray="4,3" marker-end="url(#arB)"/>
  <text x="370" y="312" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="11.5" fill="#3f5e3c" font-weight="600">OK &lt;size&gt;\n</text>
  <text x="370" y="337" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="11" fill="#8a6a4a">&lt;size octets BMP mosaïque&gt;</text>
</svg>
</div>
<div class="panel err">
<h3>Erreurs — doublon &amp; accès concurrent</h3>
<svg viewBox="0 0 500 370" xmlns="http://www.w3.org/2000/svg" font-family="Inter, sans-serif">
  <defs>
    <marker id="arG2" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="#3f5e3c"/>
    </marker>
    <marker id="arE" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="#a64b3a"/>
    </marker>
    <marker id="arB2" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="#5d6b5f"/>
    </marker>
  </defs>
  <rect x="16" y="8" width="96" height="32" rx="6" fill="#3f5e3c"/>
  <text x="64" y="29" text-anchor="middle" fill="#f4f1ea" font-size="14" font-weight="600">Client A</text>
  <rect x="202" y="8" width="96" height="32" rx="6" fill="#1f2b22"/>
  <text x="250" y="29" text-anchor="middle" fill="#f4f1ea" font-size="14" font-weight="600">Serveur</text>
  <rect x="388" y="8" width="96" height="32" rx="6" fill="#3f5e3c"/>
  <text x="436" y="29" text-anchor="middle" fill="#f4f1ea" font-size="14" font-weight="600">Client B</text>
  <line x1="64" y1="40" x2="64" y2="358" stroke="#b9b2a1" stroke-width="2" stroke-dasharray="5,4"/>
  <line x1="250" y1="40" x2="250" y2="358" stroke="#b9b2a1" stroke-width="2" stroke-dasharray="5,4"/>
  <line x1="436" y1="40" x2="436" y2="358" stroke="#b9b2a1" stroke-width="2" stroke-dasharray="5,4"/>
  <line x1="430" y1="80" x2="258" y2="80" stroke="#3f5e3c" stroke-width="2" marker-end="url(#arG2)"/>
  <text x="344" y="72" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="11.5" fill="#1f2b22">UPLOAD flowers 340000\n</text>
  <text x="344" y="97" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="10.5" fill="#8a6a4a">&lt;340000 o. drainés&gt;</text>
  <line x1="256" y1="132" x2="428" y2="132" stroke="#a64b3a" stroke-width="2" stroke-dasharray="4,3" marker-end="url(#arE)"/>
  <text x="344" y="124" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="12" fill="#a64b3a" font-weight="600">ERROR 1\n (nom pris)</text>
  <line x1="30" y1="168" x2="470" y2="168" stroke="#d0c8b6" stroke-width="1.5"/>
  <line x1="70" y1="208" x2="242" y2="208" stroke="#3f5e3c" stroke-width="2" marker-end="url(#arG2)"/>
  <text x="156" y="200" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="11.5" fill="#1f2b22">REMOVE flowers\n</text>
  <line x1="244" y1="244" x2="72" y2="244" stroke="#5d6b5f" stroke-width="2" stroke-dasharray="4,3" marker-end="url(#arB2)"/>
  <text x="156" y="236" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="12" fill="#3f5e3c" font-weight="600">OK\n</text>
  <line x1="430" y1="288" x2="258" y2="288" stroke="#3f5e3c" stroke-width="2" marker-end="url(#arG2)"/>
  <text x="344" y="280" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="11.5" fill="#1f2b22">DOWNLOAD flowers\n</text>
  <line x1="256" y1="330" x2="428" y2="330" stroke="#a64b3a" stroke-width="2" stroke-dasharray="4,3" marker-end="url(#arE)"/>
  <text x="344" y="322" text-anchor="middle" font-family="JetBrains Mono, monospace" font-size="12" fill="#a64b3a" font-weight="600">ERROR 2\n (introuvable)</text>
</svg>
</div>
</div>

<p class="note"><strong><code>SPLIT &lt;nom&gt; &lt;r&gt; &lt;c&gt;</code></strong> suit le même principe : <code>OK &lt;count&gt;\n</code> suivi de <code>&lt;row&gt; &lt;col&gt; &lt;size&gt;\n&lt;octets&gt;</code> répété <code>r × c</code> fois. Après chaque erreur (sauf <code>ERROR 5</code>), le REPL reste ouvert.</p>

---

## Architecture, concurrence et déploiement

<div class="flow">
<span class="step">Client REPL</span><span class="to">→</span>
<span class="step"><code>Socket</code> TCP</span><span class="to">→</span>
<span class="step">Thread virtuel</span><span class="to">→</span>
<span class="step"><code>ProtocolHandler</code></span><span class="to">→</span>
<span class="step"><code>TileBank</code> (<code>ConcurrentHashMap</code>)</span>
</div>

<div class="cards">
<div class="card">
<h3>Concurrence Java 25</h3>
<p>Un <strong>thread virtuel</strong> par client (<code>ClientHandler</code>). <code>TileBank</code> utilise <code>putIfAbsent</code> et <code>remove</code> atomiques, <code>list()</code> renvoie un instantané trié, et <code>Tile</code> clone son <code>byte[]</code>.</p>
</div>
<div class="card">
<h3>Découplage &amp; tests JUnit 5</h3>
<p><code>ProtocolHandler</code>, <code>FrameIO</code> et <code>TileClient</code> travaillent sur <code>InputStream</code>/<code>OutputStream</code> : toute la logique protocole, erreurs et concurrence est testée sans socket (<code>./mvnw test</code>).</p>
</div>
<div class="card">
<h3>Docker &amp; GHCR</h3>
<p><code>Dockerfile</code> multi-stage (<code>maven</code> → <code>temurin:25-jre</code>), même image pour <code>server</code> et <code>client</code>. Build multi-arch (<code>amd64</code>/<code>arm64</code>) publié automatiquement sur GHCR à chaque push sur <code>main</code>.</p>
</div>
<div class="card">
<h3>Méthode &amp; IA</h3>
<p>Issues, branches depuis <code>dev</code>, PR relues avant merge, moteur BMP repris de PW1. Claude Code utilisé en appui (client, <code>MOSAIC</code>/<code>SPLIT</code> serveur, workflow Docker) — tout relu et testé.</p>
</div>
</div>