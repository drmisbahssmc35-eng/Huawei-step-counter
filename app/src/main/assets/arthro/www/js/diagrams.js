// Schematic teaching diagrams (inline SVG, work offline). Colours use CSS variables so they follow the theme.
window.DIAGRAMS = {

  // Front view of the right knee (knee flexed 90°) with standard portals
  portals: `
<svg viewBox="0 0 320 300" role="img" aria-label="হাঁটুর সামনের দিক থেকে Portal-এর অবস্থান">
  <rect x="0" y="0" width="320" height="300" rx="14" fill="var(--svg-bg)"/>
  <path d="M95 20 C90 90 92 120 100 150 L220 150 C228 120 230 90 225 20 Z" fill="var(--svg-bone2)" stroke="var(--svg-line)" stroke-width="2"/>
  <text x="160" y="45" text-anchor="middle" class="svg-t">Femur</text>
  <ellipse cx="160" cy="105" rx="30" ry="36" fill="var(--svg-bone)" stroke="var(--svg-line)" stroke-width="2"/>
  <text x="160" y="110" text-anchor="middle" class="svg-t">Patella</text>
  <path d="M100 160 L220 160 C224 200 218 250 210 290 L110 290 C102 250 96 200 100 160 Z" fill="var(--svg-bone2)" stroke="var(--svg-line)" stroke-width="2"/>
  <text x="160" y="275" text-anchor="middle" class="svg-t">Tibia</text>
  <line x1="80" y1="155" x2="240" y2="155" stroke="var(--svg-accent2)" stroke-width="2" stroke-dasharray="6 4"/>
  <text x="236" y="172" class="svg-s">Joint line</text>
  <rect x="148" y="141" width="24" height="70" rx="6" fill="var(--svg-tendon)" stroke="var(--svg-line)" stroke-width="1.5"/>
  <text x="160" y="232" text-anchor="middle" class="svg-s">Patellar tendon</text>
  <circle cx="132" cy="146" r="7" fill="var(--svg-accent)"/><text x="58" y="138" class="svg-t">AL</text>
  <line x1="74" y1="140" x2="124" y2="145" stroke="var(--svg-accent)" stroke-width="1.5"/>
  <circle cx="188" cy="146" r="7" fill="var(--svg-accent3)"/><text x="250" y="138" class="svg-t">AM</text>
  <line x1="246" y1="140" x2="196" y2="145" stroke="var(--svg-accent3)" stroke-width="1.5"/>
  <circle cx="122" cy="60" r="6" fill="var(--svg-accent4)"/><text x="40" y="64" class="svg-s">Superolateral</text>
  <circle cx="198" cy="60" r="6" fill="var(--svg-accent4)"/><text x="208" y="64" class="svg-s">Superomedial</text>
  <text x="20" y="292" class="svg-s">ডান হাঁটু · L = Lateral · M = Medial</text>
</svg>`,

  // Tibial plateau seen from above: menisci, cruciate insertions, blood-supply zones
  menisci: `
<svg viewBox="0 0 340 240" role="img" aria-label="উপর থেকে Tibial প্লেটো ও Meniscus">
  <rect x="0" y="0" width="340" height="240" rx="14" fill="var(--svg-bg)"/>
  <path d="M30 120 C30 50 120 30 170 40 C220 30 310 50 310 120 C310 190 230 210 170 200 C110 210 30 190 30 120 Z" fill="var(--svg-bone)" stroke="var(--svg-line)" stroke-width="2"/>
  <!-- medial meniscus (C shape) on the left of the image = medial for a right knee viewed from above with anterior up -->
  <path d="M150 60 C80 50 45 95 52 130 C58 170 100 185 150 182" fill="none" stroke="var(--svg-red)" stroke-width="22" stroke-linecap="round" opacity=".55"/>
  <path d="M150 60 C80 50 45 95 52 130 C58 170 100 185 150 182" fill="none" stroke="var(--svg-pink)" stroke-width="10" stroke-linecap="round"/>
  <path d="M150 60 C80 50 45 95 52 130 C58 170 100 185 150 182" fill="none" stroke="var(--svg-white)" stroke-width="3" stroke-linecap="round"/>
  <!-- lateral meniscus (O shape) -->
  <path d="M194 84 C222 52 288 66 290 120 C292 170 236 186 198 164" fill="none" stroke="var(--svg-red)" stroke-width="22" stroke-linecap="round" opacity=".55"/>
  <path d="M194 84 C222 52 288 66 290 120 C292 170 236 186 198 164" fill="none" stroke="var(--svg-pink)" stroke-width="10" stroke-linecap="round"/>
  <path d="M194 84 C222 52 288 66 290 120 C292 170 236 186 198 164" fill="none" stroke="var(--svg-white)" stroke-width="3" stroke-linecap="round"/>
  <ellipse cx="172" cy="92" rx="12" ry="9" fill="var(--svg-accent)"/><text x="172" y="96" text-anchor="middle" class="svg-w">ACL</text>
  <ellipse cx="170" cy="190" rx="14" ry="8" fill="var(--svg-accent3)"/><text x="170" y="194" text-anchor="middle" class="svg-w">PCL</text>
  <text x="70" y="122" class="svg-t">Medial</text><text x="70" y="138" class="svg-s">(C আকৃতি)</text>
  <text x="228" y="118" class="svg-t">Lateral</text><text x="230" y="134" class="svg-s">(O আকৃতি)</text>
  <text x="170" y="22" text-anchor="middle" class="svg-s">▲ সামনে (Anterior)</text>
  <rect x="14" y="214" width="12" height="10" fill="var(--svg-red)" opacity=".55"/><text x="30" y="223" class="svg-s">Red-red (বাইরের ১/৩)</text>
  <rect x="134" y="214" width="12" height="10" fill="var(--svg-pink)"/><text x="150" y="223" class="svg-s">Red-white</text>
  <rect x="226" y="214" width="12" height="10" fill="var(--svg-white)" stroke="var(--svg-line)"/><text x="242" y="223" class="svg-s">White-white</text>
</svg>`,

  // Triangulation: scope and instrument converge on one target
  triangulation: `
<svg viewBox="0 0 320 220" role="img" aria-label="Triangulation">
  <rect x="0" y="0" width="320" height="220" rx="14" fill="var(--svg-bg)"/>
  <path d="M40 150 C100 120 220 120 280 150 L280 200 L40 200 Z" fill="var(--svg-bone)" stroke="var(--svg-line)" stroke-width="2"/>
  <circle cx="160" cy="132" r="9" fill="var(--svg-accent2)"/><text x="160" y="166" text-anchor="middle" class="svg-t">লক্ষ্য (Target)</text>
  <line x1="40" y1="30" x2="152" y2="128" stroke="var(--svg-accent)" stroke-width="8" stroke-linecap="round"/>
  <text x="20" y="22" class="svg-t">Scope (AL portal)</text>
  <line x1="280" y1="30" x2="168" y2="128" stroke="var(--svg-accent3)" stroke-width="6" stroke-linecap="round"/>
  <text x="196" y="22" class="svg-t">Probe (AM portal)</text>
  <path d="M128 104 A40 40 0 0 0 192 104" fill="none" stroke="var(--svg-line)" stroke-dasharray="4 3"/>
  <text x="160" y="74" text-anchor="middle" class="svg-s">দুই যন্ত্রের মধ্যে কোণ</text>
  <text x="160" y="190" text-anchor="middle" class="svg-s">দুটি যন্ত্র ‘V’ আকারে একই বিন্দুতে মিলবে</text>
</svg>`,

  // Systematic diagnostic tour
  tour: `
<svg viewBox="0 0 340 250" role="img" aria-label="Diagnostic arthroscopy-র ধারাবাহিক রুট">
  <rect x="0" y="0" width="340" height="250" rx="14" fill="var(--svg-bg)"/>
  <g class="svg-t">
    <rect x="110" y="12" width="120" height="30" rx="8" fill="var(--svg-bone)" stroke="var(--svg-line)"/><text x="170" y="32" text-anchor="middle">১. Suprapatellar pouch</text>
    <rect x="110" y="56" width="120" height="30" rx="8" fill="var(--svg-bone)" stroke="var(--svg-line)"/><text x="170" y="76" text-anchor="middle">২. Patellofemoral</text>
    <rect x="12" y="100" width="110" height="30" rx="8" fill="var(--svg-bone)" stroke="var(--svg-line)"/><text x="67" y="120" text-anchor="middle">৪. Medial gutter</text>
    <rect x="218" y="100" width="110" height="30" rx="8" fill="var(--svg-bone)" stroke="var(--svg-line)"/><text x="273" y="120" text-anchor="middle">৩. Lateral gutter</text>
    <rect x="12" y="148" width="104" height="40" rx="8" fill="var(--svg-bone)" stroke="var(--svg-line)"/><text x="64" y="165" text-anchor="middle">৫. Medial</text><text x="64" y="181" text-anchor="middle" class="svg-s">Compartment</text>
    <rect x="128" y="148" width="84" height="40" rx="8" fill="var(--svg-bone)" stroke="var(--svg-line)"/><text x="170" y="165" text-anchor="middle">৬. Notch</text><text x="170" y="181" text-anchor="middle" class="svg-s">ACL / PCL</text>
    <rect x="224" y="148" width="104" height="40" rx="8" fill="var(--svg-bone)" stroke="var(--svg-line)"/><text x="276" y="165" text-anchor="middle">৭. Lateral</text><text x="276" y="181" text-anchor="middle" class="svg-s">Compartment</text>
    <rect x="95" y="202" width="150" height="30" rx="8" fill="var(--svg-bone2)" stroke="var(--svg-line)"/><text x="170" y="222" text-anchor="middle">৮. Posterior (প্রয়োজনে)</text>
  </g>
  <g stroke="var(--svg-accent)" stroke-width="2" fill="none" marker-end="url(#ar)">
    <path d="M170 42 V54"/><path d="M230 78 C260 82 270 90 272 98"/><path d="M218 115 H124"/>
    <path d="M64 130 V146"/><path d="M116 168 H126"/><path d="M212 168 H222"/><path d="M276 188 C274 208 262 214 247 216"/>
  </g>
  <defs><marker id="ar" markerWidth="8" markerHeight="8" refX="6" refY="4" orient="auto"><path d="M0 0 L8 4 L0 8 Z" fill="var(--svg-accent)"/></marker></defs>
</svg>`,

  // Meniscal tear patterns
  tears: `
<svg viewBox="0 0 340 200" role="img" aria-label="Meniscus tear-এর ধরন">
  <rect x="0" y="0" width="340" height="200" rx="14" fill="var(--svg-bg)"/>
  <g fill="none" stroke="var(--svg-pink)" stroke-width="16" stroke-linecap="round">
    <path d="M20 70 C40 30 80 30 100 70"/><path d="M130 70 C150 30 190 30 210 70"/><path d="M240 70 C260 30 300 30 320 70"/>
    <path d="M20 160 C40 120 80 120 100 160"/><path d="M130 160 C150 120 190 120 210 160"/><path d="M240 160 C260 120 300 120 320 160"/>
  </g>
  <g stroke="var(--svg-red)" stroke-width="3" fill="none">
    <path d="M30 62 C45 38 75 38 90 62"/>
    <path d="M170 33 L170 47"/>
    <path d="M246 70 C262 42 298 42 314 70" stroke-dasharray="3 3"/>
    <path d="M40 142 L52 132 L60 142 L70 132"/>
    <path d="M140 160 C150 140 160 132 170 128 C180 124 190 132 196 142"/><path d="M168 140 L190 100"/>
    <path d="M314 150 L326 150"/>
  </g>
  <g class="svg-s" text-anchor="middle">
    <text x="60" y="92">লম্বালম্বি (Longitudinal)</text><text x="170" y="92">Radial</text><text x="280" y="92">Horizontal</text>
    <text x="60" y="182">Flap / Oblique</text><text x="170" y="182">Bucket-handle (সরে যায়)</text><text x="280" y="182">Root tear</text>
  </g>
</svg>`,

  // Cartilage grading (Outerbridge)
  cartilage: `
<svg viewBox="0 0 340 190" role="img" aria-label="Outerbridge cartilage grade">
  <rect x="0" y="0" width="340" height="190" rx="14" fill="var(--svg-bg)"/>
  <g stroke="var(--svg-line)" stroke-width="1.5">
    <rect x="10" y="40" width="60" height="40" fill="var(--svg-cart)"/><rect x="10" y="80" width="60" height="50" fill="var(--svg-bone2)"/>
    <rect x="76" y="40" width="60" height="40" fill="var(--svg-cart2)"/><rect x="76" y="80" width="60" height="50" fill="var(--svg-bone2)"/>
    <path d="M142 40 h60 v40 h-60 z" fill="var(--svg-cart)"/><path d="M160 40 l4 22 l4 -22 M180 40 l3 14 l3 -14" fill="var(--svg-bg)"/><rect x="142" y="80" width="60" height="50" fill="var(--svg-bone2)"/>
    <path d="M208 40 h60 v40 h-60 z" fill="var(--svg-cart)"/><path d="M218 40 l6 34 l10 0 l6 -34 M246 40 l4 30 l8 0 l4 -30" fill="var(--svg-bg)"/><rect x="208" y="80" width="60" height="50" fill="var(--svg-bone2)"/>
    <path d="M274 40 h12 v40 h-12 z M318 40 h12 v40 h-12 z" fill="var(--svg-cart)"/><rect x="274" y="80" width="56" height="50" fill="var(--svg-red)" opacity=".8"/>
  </g>
  <g class="svg-t" text-anchor="middle"><text x="40" y="28">০</text><text x="106" y="28">I</text><text x="172" y="28">II</text><text x="238" y="28">III</text><text x="302" y="28">IV</text></g>
  <g class="svg-s" text-anchor="middle"><text x="40" y="146">স্বাভাবিক</text><text x="106" y="146">নরম, ফোলা</text><text x="172" y="146">ফাটল &lt;১/২"</text><text x="238" y="146">ফাটল &gt;১/২"</text><text x="302" y="146">হাড় খোলা</text></g>
  <text x="170" y="170" text-anchor="middle" class="svg-s">উপরের স্তর = Cartilage · নিচের স্তর = Subchondral bone · ১/২ ইঞ্চি ≈ ১.৩ সেমি</text>
</svg>`,

  // ACL anatomy / tunnel positions (schematic lateral view of notch)
  acl: `
<svg viewBox="0 0 340 230" role="img" aria-label="ACL ও Tunnel-এর অবস্থান">
  <rect x="0" y="0" width="340" height="230" rx="14" fill="var(--svg-bg)"/>
  <path d="M40 20 C40 100 60 130 120 140 C170 148 230 140 260 120 C290 100 300 60 300 20 Z" fill="var(--svg-bone2)" stroke="var(--svg-line)" stroke-width="2"/>
  <text x="170" y="40" text-anchor="middle" class="svg-t">Femur — Lateral condyle-এর ভেতরের দেয়াল</text>
  <path d="M40 170 L300 170 L300 220 L40 220 Z" fill="var(--svg-bone2)" stroke="var(--svg-line)" stroke-width="2"/>
  <text x="250" y="202" text-anchor="middle" class="svg-t">Tibia</text>
  <path d="M205 118 C190 135 150 155 118 170" stroke="var(--svg-accent)" stroke-width="14" stroke-linecap="round" fill="none"/>
  <path d="M215 108 C205 132 175 158 145 170" stroke="var(--svg-accent3)" stroke-width="9" stroke-linecap="round" fill="none" opacity=".9"/>
  <circle cx="210" cy="112" r="16" fill="none" stroke="var(--svg-accent2)" stroke-width="2.5" stroke-dasharray="4 3"/>
  <circle cx="128" cy="172" r="16" fill="none" stroke="var(--svg-accent2)" stroke-width="2.5" stroke-dasharray="4 3"/>
  <text x="236" y="98" class="svg-s">Femoral tunnel</text><text x="236" y="112" class="svg-s">(পেছনে-নিচে)</text>
  <text x="88" y="206" class="svg-s">Tibial tunnel</text>
  <text x="104" y="96" class="svg-s">AM bundle (নীল)</text><text x="104" y="110" class="svg-s">PL bundle (বেগুনি)</text>
</svg>`
};
