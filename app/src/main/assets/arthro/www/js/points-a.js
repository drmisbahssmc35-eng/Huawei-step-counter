// Per-concept learning cards for each lesson step.
// POINTS[day][stepIndex] = [ [label, googleImageQuery, youtubeQuery, easyExplanation], ... ]
window.POINTS = window.POINTS || {};
Object.assign(POINTS, {

1: [
  [['4 mm arthroscope কী', '4mm 30 degree arthroscope knee', 'what is knee arthroscopy camera inside knee animation', 'একটা কলমের মত সরু লম্বা টিউব, যার মাথায় লেন্স। পেছনে ক্যামেরা লাগালে হাঁটুর ভেতরের ছবি টিভিতে বড় হয়ে দেখা যায় — যেন হাঁটুর ভেতরে একটা ছোট্ট চোখ ঢুকিয়ে দেওয়া হলো।'],
   ['ছোট Portal = দ্রুত সুস্থতা', 'knee arthroscopy portal incision scars', 'knee arthroscopy vs open surgery recovery', 'Open surgery-তে ১০–১৫ সেমি কাটা লাগে; Arthroscopy-তে ২–৩টা ৫ মিমির ছিদ্র। কম কাটা মানে কম ব্যথা, কম Infection আর রোগী পরদিনই হাঁটতে পারে।']],
  [['Meniscus tear — সবচেয়ে কমন Indication', 'meniscus tear arthroscopic view', 'arthroscopic meniscus tear treatment animation', 'Meniscus হাঁটুর ভেতরের রাবারের কুশন। এটা ছিঁড়লে হাঁটুতে ব্যথা ও আটকে যাওয়া হয় — Arthroscopy দিয়ে ছেঁড়া অংশ কাটা বা সেলাই করা যায়।'],
   ['ACL reconstruction', 'ACL reconstruction arthroscopic graft in place', 'ACL reconstruction surgery animation', 'ACL হলো হাঁটুর ভেতরের একটা দড়ি যা হাঁটু সামনে সরে যেতে দেয় না। ছিঁড়ে গেলে নতুন Tendon (Graft) লাগিয়ে দড়ি বানিয়ে দেওয়া হয়।'],
   ['Loose body বের করা', 'loose body knee arthroscopy removal', 'arthroscopic loose body removal knee', 'হাঁটুর ভেতরে ভেঙে পড়া ছোট হাড়/Cartilage-এর টুকরা — দরজার কব্জায় পাথর আটকানোর মত হাঁটু আটকে দেয়। Grasper দিয়ে বের করে দেওয়া হয়।']],
  [['Degenerative tear + OA-তে আগে Physiotherapy', 'degenerative meniscus tear knee osteoarthritis MRI', 'arthroscopic meniscectomy vs physiotherapy degenerative tear evidence', 'বয়সের সাথে Meniscus-এ ক্ষয়জনিত ফাটল খুব সাধারণ — এটা ব্যথার আসল কারণ নয়, আসল কারণ Arthritis। তাই কাটলে লাভ হয় না; ব্যায়াম ও ওজন কমানোই প্রথম চিকিৎসা।'],
   ['Contraindication', 'knee skin infection cellulitis', 'contraindications knee arthroscopy', 'যেখানে ছিদ্র করবেন সেখানে চামড়ায় Infection থাকলে জীবাণু Joint-এ ঢুকে পড়বে। এমন অবস্থায় আগে Infection সারাতে হবে।']],
],

2: [
  [['Femur, Tibia, Patella', 'knee joint bones anatomy femur tibia patella labeled', 'knee joint anatomy bones 3D', 'হাঁটু তিনটি হাড়ের মিলনস্থল: উপরে Femur (উরু), নিচে Tibia (শিন), সামনে Patella (মালাই চাকি)। Fibula পাশে থাকে কিন্তু হাঁটুর Joint-এ অংশ নেয় না।'],
   ['তিনটি Compartment', 'knee three compartments medial lateral patellofemoral diagram', 'knee compartments medial lateral patellofemoral explained', 'হাঁটুকে তিনটা ঘর ভাবুন: ভেতরের দিকের ঘর (Medial), বাইরের দিকের ঘর (Lateral), আর সামনের Patella-র নিচের ঘর (Patellofemoral)।']],
  [['Joint line ও Patellar tendon মার্কিং', 'knee arthroscopy skin marking landmarks patellar tendon joint line', 'knee arthroscopy landmarks marking before portal', 'Patella-র নিচে মোটা দড়ির মত Patellar tendon, আর তার দুই পাশে নরম খাঁজ — এগুলো কলমে এঁকে রাখলে কোথায় ছিদ্র করবেন সহজে বোঝা যায়।'],
   ['Fluid দেওয়ার আগেই আঁকুন', 'knee arthroscopy marked landmarks distended knee', 'knee arthroscopy setup surface anatomy', 'Fluid দিলে হাঁটু বেলুনের মত ফুলে যায়, হাড়ের কিনারা আর হাতে বোঝা যায় না। তাই শুরুতেই আঁকা।']],
  [['Articular cartilage', 'normal articular cartilage arthroscopic view femoral condyle', 'normal knee arthroscopy cartilage appearance', 'হাড়ের মাথায় চকচকে সাদা মসৃণ আবরণ — যেন নন-স্টিক প্যানের কোটিং। এর জন্যই হাঁটু ঘষা ছাড়া মসৃণভাবে নড়ে।'],
   ['Intercondylar notch-এ ACL ও PCL', 'intercondylar notch ACL PCL arthroscopic view', 'ACL PCL anatomy arthroscopic view notch', 'দুই Condyle-এর মাঝের খাঁজটাই Notch। এখানে ACL আর PCL দুটো দড়ি “X” এর মত ক্রস করে থাকে।'],
   ['Suprapatellar pouch ও Popliteus tendon', 'suprapatellar pouch arthroscopy view', 'suprapatellar pouch lateral gutter popliteus tendon arthroscopy', 'Patella-র উপরে একটা বড় থলি (Pouch) আছে — Loose body এখানে লুকায়। বাইরের দিকের খাঁজে (Lateral gutter) Popliteus tendon দেখা যায়।']],
],

3: [
  [['Medial meniscus = C, Lateral = O', 'medial lateral meniscus C shape O shape superior view', 'meniscus anatomy animation medial lateral', 'উপর থেকে দেখলে ভেতরেরটা ইংরেজি “C” আর বাইরেরটা প্রায় গোল “O”। Medial-টা Capsule ও deep MCL-এ শক্ত করে আটকানো, তাই চাপ এড়াতে পারে না — বেশি ছেঁড়ে।'],
   ['Hoop stress', 'meniscus hoop stress diagram', 'meniscus hoop stress biomechanics explained', 'ব্যারেলের চারপাশের লোহার রিং যেমন কাঠগুলো ধরে রাখে, Meniscus-এর গোল আঁশ (circumferential fibers) চাপকে বাইরের দিকে ছড়িয়ে ধরে রাখে। এটাই Hoop stress।']],
  [['Red-red, Red-white, White-white zone', 'meniscus vascular zones red red white white diagram', 'meniscus blood supply zones healing', 'Meniscus-এর শুধু বাইরের কিনারায় রক্ত যায়। রক্ত যেখানে আছে (Red-red) সেলাই করলে জোড়া লাগে; ভেতরের সাদা অংশে রক্ত নেই তাই জোড়া লাগে না।']],
  [['ACL ও PCL-এর কাজ', 'ACL PCL anatomy diagram knee', 'ACL PCL function animation anterior posterior translation', 'ACL = Anterior: Tibia-কে সামনে যেতে দেয় না। PCL = Posterior: Tibia-কে পেছনে যেতে দেয় না। নামের প্রথম অক্ষরেই কাজ লুকানো।'],
   ['MCL ও LCL', 'MCL LCL knee collateral ligaments anatomy', 'collateral ligaments knee MCL LCL valgus varus', 'দুই পাশের দুটো দড়ি: ভেতরে MCL — হাঁটু ভেতরে বেঁকে যাওয়া (Valgus) ঠেকায়; বাইরে LCL — বাইরে বেঁকে যাওয়া (Varus) ঠেকায়।']],
],

4: [
  [['30° বনাম 70° Arthroscope', '30 degree vs 70 degree arthroscope lens tip', '30 degree vs 70 degree arthroscope field of view', '0° Scope সোজা সামনে দেখে। 30° Scope একটু কাত হয়ে দেখে — ঘোরালে চারপাশ দেখা যায়। 70° আরও বেশি কাত — কোণা আর পেছনের অংশ দেখার জন্য।'],
   ['Light post ঘোরানো', 'arthroscope light post camera head orientation', 'how to rotate 30 degree arthroscope light post technique', 'Camera head স্থির রেখে শুধু Light cable লাগানোর খুঁটিটা (Light post) ঘোরালে লেন্সের মুখ ঘোরে — ছবি সোজা থাকে, কিন্তু দেখার দিক বদলায়।'],
   ['Sheath ও Blunt trocar', 'arthroscope sheath blunt obturator trocar', 'arthroscope sheath trocar insertion knee', 'Sheath হলো Scope-এর খাপ, যার ভেতর দিয়ে Fluid যায়। ঢোকানোর সময় ভোঁতা Trocar ব্যবহার করুন — ধারালো হলে Cartilage-এ আঁচড় লাগে।']],
  [['Arthroscopy tower', 'arthroscopy tower camera light source pump monitor', 'arthroscopy tower setup explained', 'টাওয়ারে থাকে: মনিটর, ক্যামেরা কন্ট্রোল, Light source, Fluid pump আর Shaver-এর কন্ট্রোল। সব একসাথে এক ট্রলিতে।'],
   ['White balance', 'arthroscopy camera white balance gauze', 'arthroscope white balance how to', 'ঢোকানোর আগে সাদা গজ ক্যামেরার সামনে ধরে White balance বাটন চাপুন — ক্যামেরা শিখে নেয় “সাদা কোনটা”, তখন সব রং সঠিক দেখায়।'],
   ['Fluid pump ও চাপ', 'arthroscopy fluid pump pressure setting', 'arthroscopy pump pressure flow explained', 'Pump হাঁটুতে Saline ঢুকিয়ে ফুলিয়ে রাখে যাতে দেখা যায়। চাপ খুব বেশি হলে পানি পায়ের মাংসে ঢুকে বিপদ (Extravasation)।']],
  [['Probe', 'arthroscopic probe hook knee meniscus', 'arthroscopic probe use knee meniscus probing', 'Probe হলো হুকওয়ালা সরু কাঠি — সার্জনের “আঙুল”। এ দিয়ে Meniscus টেনে, Cartilage টিপে পরীক্ষা করা হয়; এটা কাটে না।'],
   ['Basket punch ও Grasper', 'arthroscopic basket punch grasper forceps', 'arthroscopic basket punch meniscectomy technique', 'Basket punch মুখ দিয়ে ছোট ছোট কামড়ে Meniscus কাটে; কাটা টুকরা ভেতরে পড়ে থাকে। Grasper চিমটার মত শক্ত করে ধরে টুকরা বের করে আনে।'],
   ['Shaver ও Burr', 'arthroscopic shaver blade burr tip', 'arthroscopic shaver how it works knee', 'Shaver-এর মাথায় ঘুরন্ত ব্লেড আর সাকশন — নরম Tissue চেঁছে টেনে নেয়। Burr হলো ঘুরন্ত গোল ঘষা-যন্ত্র — হাড় চাঁছার জন্য।'],
   ['RF device', 'radiofrequency ablation probe arthroscopy', 'radiofrequency device arthroscopy coagulation', 'RF তাপ দিয়ে রক্তনালী বন্ধ (Coagulation) আর Tissue কাটে। বেশি সময় এক জায়গায় রাখলে তাপে Cartilage নষ্ট হতে পারে।']],
],

5: [
  [['WHO surgical safety checklist ও Side marking', 'surgical site marking knee arrow', 'WHO surgical safety checklist time out', 'অপারেশনের আগে সবাই থেমে মিলিয়ে নেয়: সঠিক রোগী, সঠিক পা, Consent, Antibiotic। পায়ে কলম দিয়ে তীর আঁকা থাকে যাতে ভুল পায়ে অপারেশন না হয়।'],
   ['EUA — Examination under anesthesia', 'examination under anesthesia lachman pivot shift', 'pivot shift test under anesthesia', 'রোগী অজ্ঞান থাকলে মাংসপেশি ঢিলে থাকে, ব্যথাও নেই — তখন Ligament টেস্ট (Lachman, Pivot shift) সবচেয়ে নির্ভুল।']],
  [['Leg holder', 'knee arthroscopy leg holder positioning', 'knee arthroscopy leg holder setup', 'উরুটা একটা ক্ল্যাম্পে আটকানো, টেবিলের পায়ের অংশ নামানো — হাঁটু ৯০° ঝুলে থাকে। ঠেলে Valgus চাপ দিতে সহজ।'],
   ['Lateral post', 'knee arthroscopy lateral post positioning', 'lateral post knee arthroscopy positioning valgus', 'উরুর পাশে একটা খুঁটি; পা খুঁটির উপর ঠেস দিয়ে ভেতরে চাপ দিলে Medial দিক খোলে। পা টেবিলেই থাকে।'],
   ['Common peroneal nerve রক্ষা', 'common peroneal nerve fibular neck anatomy', 'common peroneal nerve injury foot drop anatomy', 'Fibula-র মাথার চারপাশে Nerve-টা চামড়ার ঠিক নিচে পেঁচিয়ে থাকে। শক্ত কিছুতে চাপ খেলে পা ঝুলে যায় (Foot drop) — তাই প্যাড দিন।']],
  [['Thigh tourniquet', 'thigh tourniquet knee arthroscopy', 'pneumatic tourniquet application thigh', 'উরুর উঁচুতে একটা বাতাসের কাফ — ফোলালে রক্ত আসা বন্ধ, ভেতর পরিষ্কার দেখা যায়। সময় লিখে রাখুন, বেশিক্ষণ রাখা ক্ষতিকর।'],
   ['মনিটর সামনে — Ergonomics', 'knee arthroscopy operating room layout monitor position', 'arthroscopy operating room setup ergonomics', 'চোখ যেদিকে, হাতও সেদিকে কাজ করবে। মনিটর সার্জনের সরাসরি সামনে (রোগীর উল্টো পাশে) থাকলে ঘাড় ঘোরাতে হয় না, হাত-চোখ মেলে।']],
],

6: [
  [['Anterolateral portal', 'anterolateral portal knee arthroscopy location', 'anterolateral portal placement knee arthroscopy', 'Patellar tendon-এর বাইরের কিনারা থেকে ১ আঙুল বাইরে, Joint line থেকে ১ আঙুল উপরে — নরম খাঁজে। এখান দিয়ে ক্যামেরা ঢোকে।'],
   ['ব্লেডের ধার উপরে', 'number 11 blade portal incision knee arthroscopy', 'knee arthroscopy portal incision technique blade up', 'ব্লেডের ঠিক নিচে Meniscus শুয়ে আছে। ধার উপরে রাখলে বেশি ঢুকে গেলেও Meniscus কাটবে না।']],
  [['Anteromedial (AM) portal — Spinal needle দিয়ে', 'anteromedial portal spinal needle localization arthroscopic view', 'anteromedial portal spinal needle localization knee', 'আগে ভেতর থেকে ক্যামেরায় দেখুন, বাইরে থেকে একটা সুই ঢোকান — সুই যদি ঠিক Meniscus-এর উপর দিয়ে কাজের জায়গায় পৌঁছায়, তখনই সেখানে কাটুন।'],
   ['Infrapatellar branch of saphenous nerve', 'infrapatellar branch saphenous nerve knee anatomy', 'infrapatellar branch saphenous nerve anatomy arthroscopy', 'হাঁটুর সামনে-ভেতরে চামড়ার নিচ দিয়ে একটা সরু Nerve যায়। কাটা পড়লে সেখানে চামড়া অবশ লাগে — ক্ষতিকর নয় কিন্তু রোগী বিরক্ত হয়।']],
  [['Posteromedial portal', 'posteromedial portal knee transillumination', 'posteromedial portal knee arthroscopy technique', 'হাঁটু ৯০°, ক্যামেরার আলো ভেতর থেকে চামড়ায় দেখা যায় (Transillumination) — শিরা কোথায় দেখে নিয়ে MCL-এর পেছনে সুই দিয়ে জায়গা ঠিক করে কাটা।'],
   ['Posterolateral portal — Biceps-এর সামনে', 'posterolateral portal knee biceps femoris peroneal nerve', 'posterolateral portal knee arthroscopy', 'Common peroneal nerve থাকে Biceps femoris tendon-এর ঠিক পেছনে। তাই সবসময় Biceps-এর সামনে থাকুন।'],
   ['Superolateral portal', 'superolateral portal knee arthroscopy patellar tracking', 'superolateral portal patellar tracking arthroscopy', 'Patella-র উপরের কোণা দিয়ে ঢুকলে উপর থেকে Patella কীভাবে খাঁজে চলে (Tracking) তা চমৎকার দেখা যায়।']],
],

8: [
  [['Horizon ঠিক রাখা', 'arthroscopy camera horizon orientation monitor', 'arthroscopy camera orientation horizon basics', 'স্ক্রিনে মেঝে নিচে আর ছাদ উপরে থাকতে হবে — মানে Camera head ঘোরাবেন না। ছবি বাঁকা হলে মাথা গুলিয়ে যায়।'],
   ['Bracing — হাত ঠেকিয়ে রাখা', 'arthroscope hand position bracing knee', 'how to hold arthroscope camera technique', 'Scope ধরা হাতের আঙুল রোগীর হাঁটুতে ঠেকিয়ে রাখুন। স্ক্রিনে সবকিছু ২০–৩০ গুণ বড় — সামান্য কাঁপুনিও বড় নড়া হয়ে যায়।']],
  [['Triangulation — V আকার', 'arthroscopic triangulation diagram scope probe', 'arthroscopic triangulation technique tips', 'দুই হাতে দুই যন্ত্র — একটায় ক্যামেরা, আরেকটায় Probe। দুটো দুই দিক থেকে এসে একই বিন্দুতে মেলে, ইংরেজি “V” এর মত।'],
   ['Probe খুঁজে না পেলে', 'arthroscopy probe along scope shaft', 'arthroscopy triangulation finding instrument', 'ক্যামেরা একটু পিছিয়ে বড় এলাকা দেখুন, তারপর Probe-কে Scope-এর গা ঘেঁষে এগিয়ে আনুন — Probe ঠিক স্ক্রিনে এসে পড়বে।']],
  [['২D ছবিতে Depth বোঝা', 'arthroscopy depth perception 2D monitor', 'arthroscopy depth perception training', 'স্ক্রিন সমতল ছবি দেখায় — দূরত্ব বোঝা কঠিন। যন্ত্র কিছু ছুঁলো কিনা আর তার ছায়া দেখে দূরত্ব বুঝুন।']],
],

9: [
  [['প্রতিবার একই ক্রম', 'diagnostic knee arthroscopy sequence chart', 'systematic diagnostic knee arthroscopy step by step', 'পুরো হাঁটু প্রতিবার একই রুটে ঘুরুন — যেমন বাজারের লিস্ট ধরে কেনাকাটা। তাহলে ছোট টুকরা বা লুকানো Tear বাদ পড়ে না।']],
  [['Suprapatellar pouch ও PFJ', 'suprapatellar pouch patellofemoral joint arthroscopic view', 'arthroscopy patellofemoral joint view patella trochlea', 'হাঁটু সোজা রেখে প্রথমে Patella-র উপরের থলি, তারপর Patella-র নিচের পৃষ্ঠ আর Trochlea-র খাঁজ দেখুন।'],
   ['Lateral ও Medial gutter', 'lateral gutter knee arthroscopy popliteus', 'knee arthroscopy gutters loose body', 'হাঁটুর দুই পাশের লম্বা খাঁজ — গড়িয়ে যাওয়া Loose body এখানে জমে। বাইরের খাঁজে Popliteus tendon দেখা যায়।']],
  [['Medial compartment — Valgus', 'medial compartment knee arthroscopy valgus stress view meniscus', 'medial compartment arthroscopy valgus stress technique', 'হাঁটু একটু ভাঁজ (২০–৩০°) করে পায়ে ভেতরের দিকে চাপ (Valgus) দিলে ভেতরের ঘর খোলে — তখন Medial meniscus-এর পেছনের অংশ দেখা যায়।'],
   ['Notch — ACL probe test', 'ACL probing arthroscopy intercondylar notch', 'ACL probing arthroscopy tension test', 'হাঁটু ৯০°-এ রেখে Probe দিয়ে ACL টেনে দেখুন — শক্ত টান থাকলে ঠিক আছে, ঢিলে হলে ছেঁড়া।'],
   ['Lateral compartment — Figure-of-four', 'figure of four position knee arthroscopy lateral compartment', 'figure of four position lateral compartment arthroscopy', 'পা দিয়ে “৪” বানান: গোড়ালি অন্য পায়ের উপর, হাঁটু বাইরে ঝোলে — বাইরের ঘর (Lateral) খুলে যায়।'],
   ['Posterior compartment — Gillquist view', 'Gillquist view posteromedial compartment arthroscopy', 'modified gillquist view posteromedial compartment', 'ক্যামেরা Notch-এর ফাঁক দিয়ে PCL আর Medial condyle-এর মাঝ দিয়ে পেছনে ঠেলে দিলে হাঁটুর পেছনের ঘর দেখা যায়।']],
],

10: [
  [['স্বাভাবিক Cartilage, Meniscus, ACL', 'normal knee arthroscopy findings cartilage meniscus ACL', 'normal knee arthroscopy anatomy tour', 'স্বাভাবিক Cartilage চকচকে সাদা ও শক্ত; Meniscus-এর ভেতরের কিনারা ছুরির মত পাতলা ও মসৃণ; ACL টানটান সাদা আঁশ।']],
  [['Meniscus-এর নিচের পৃষ্ঠ উল্টে দেখা', 'probing undersurface meniscus tear arthroscopy', 'probing meniscus undersurface tear arthroscopy', 'অনেক Tear নিচের দিকে লুকানো থাকে। Probe-এর হুক কিনারার নিচে ঢুকিয়ে Meniscus একটু উল্টে দেখুন — কার্পেট উল্টে ময়লা খোঁজার মত।'],
   ['Probe দিয়ে মাপা', 'calibrated arthroscopic probe measuring cartilage defect', 'measuring cartilage defect arthroscopy probe', 'Probe-এর হুকের দৈর্ঘ্য জানা (প্রায় ৩–৫ মিমি) — এটাকে স্কেল বানিয়ে ক্ষতের আকার আন্দাজ করুন।']],
  [['Synovitis', 'synovitis arthroscopic view knee red villous', 'arthroscopic synovitis knee appearance', 'স্বাভাবিক Synovium পাতলা, হালকা গোলাপি। প্রদাহ হলে মোটা, লাল আর আঙুলের মত ঝুলন্ত (Villous) হয়।'],
   ['Empty notch sign', 'empty notch sign ACL tear arthroscopy', 'empty notch sign ACL tear arthroscopy', 'ACL যেখানে লাগানো থাকে (Lateral condyle-এর ভেতরের দেয়াল) সেটা খালি দেখলে বুঝবেন ACL সেখান থেকে ছিঁড়ে গেছে।'],
   ['PVNS', 'PVNS knee arthroscopy brown synovium', 'pigmented villonodular synovitis knee arthroscopy', 'Synovium বাদামি রং আর ঝোপের মত — রক্তের লৌহ (Hemosiderin) জমে এমন রং হয়। এটা একটা টিউমারের মত রোগ।']],
],

11: [
  [['Outerbridge grade I–IV', 'Outerbridge classification arthroscopic images grade 1 2 3 4', 'Outerbridge classification cartilage arthroscopy', 'I = নরম, II = ছোট ফাটল (আধা ইঞ্চির কম), III = বড় ফাটল (আধা ইঞ্চির বেশি), IV = হাড় বেরিয়ে গেছে। II আর III আলাদা হয় ক্ষতের মাপে।']],
  [['ICRS grade — গভীরতা দিয়ে', 'ICRS cartilage grading depth diagram', 'ICRS cartilage lesion classification explained', 'Cartilage-এর পুরুত্বকে একটা গ্লাস ভাবুন: অর্ধেকের কম গভীর = ২, অর্ধেকের বেশি = ৩, তলা (হাড়) পর্যন্ত = ৪।']],
  [['Kissing lesion', 'kissing lesion knee cartilage femur tibia', 'kissing lesions knee cartilage', 'Femur আর Tibia-র মুখোমুখি দুই পৃষ্ঠেই ক্ষত — একটা আরেকটাকে ঘষে। এমন হলে চিকিৎসার ফল খারাপ।'],
   ['রিপোর্টে ক্ষত লেখা', 'knee arthroscopy report cartilage lesion documentation', 'how to document cartilage lesion arthroscopy', 'কোথায় (কোন Compartment, কোন পৃষ্ঠ), কত বড় (মিমি), কত গভীর (Grade), কিনারা কেমন — এই চারটা লিখলেই রিপোর্ট সম্পূর্ণ।']],
],

12: [
  [['Longitudinal ও Bucket-handle tear', 'bucket handle meniscus tear arthroscopic view displaced notch', 'bucket handle meniscus tear arthroscopic', 'Meniscus লম্বালম্বি চিরে গেলে Longitudinal tear। চেরা অংশ বড় হয়ে বালতির হাতলের মত Notch-এ উল্টে গেলে Bucket-handle — হাঁটু আটকে যায়।'],
   ['Radial tear', 'radial meniscus tear arthroscopic view', 'radial meniscus tear explained', 'ভেতরের কিনারা থেকে বাইরের দিকে আড়াআড়ি কাটা — গোল আঁশগুলো কেটে যায়, তাই Hoop stress নষ্ট হয়।'],
   ['Horizontal (cleavage) tear', 'horizontal cleavage meniscus tear parameniscal cyst', 'horizontal meniscus tear parameniscal cyst', 'Meniscus উপর-নিচ দুই স্তরে ভাগ হয়ে যায়, বইয়ের পাতার মত। বয়স্কদের হয়; ফাঁক দিয়ে পানি বেরিয়ে পাশে Cyst হয়।']],
  [['Root tear', 'medial meniscus posterior root tear arthroscopic', 'meniscus root tear explained', 'Meniscus দুই মাথায় Tibia-য় আটকানো। মাথা (Root) ছিঁড়লে পুরো Meniscus ঢিলে হয়ে বাইরে সরে যায় — থাকলেও কাজ করে না।']],
  [['Double PCL sign (MRI)', 'double PCL sign MRI bucket handle', 'double PCL sign MRI bucket handle tear', 'Bucket-handle-এর উল্টে যাওয়া টুকরা PCL-এর ঠিক নিচে শুয়ে থাকে — MRI-তে দুটো PCL মনে হয়।'],
   ['McMurray ও Thessaly test', 'McMurray test thessaly test meniscus', 'McMurray test thessaly test demonstration', 'McMurray: হাঁটু ভাঁজ করে ঘুরিয়ে সোজা করলে “ক্লিক” ও ব্যথা। Thessaly: ২০° ভাঁজ করে এক পায়ে দাঁড়িয়ে ঘুরলে Joint line-এ ব্যথা।']],
],

13: [
  [['Peripheral rim রক্ষা', 'partial meniscectomy preserved peripheral rim arthroscopy', 'partial meniscectomy principles preserve rim', 'Meniscus-এর বাইরের কিনারা ঝুড়ির রিং-এর মত — এটা থাকলে Meniscus কাজ করে। তাই শুধু ছেঁড়া অংশ কাটুন, রিং রাখুন।'],
   ['মসৃণ Contour', 'meniscectomy smooth contour shaver arthroscopy', 'meniscectomy contouring shaver technique', 'কাটার পর কিনারায় হঠাৎ ধাপ থাকলে সেখান থেকে আবার ছিঁড়ে। তাই Shaver দিয়ে ঢালু ও মসৃণ করুন।']],
  [['Basket দিয়ে ছোট কামড়', 'arthroscopic basket forceps meniscus biting', 'arthroscopic basket punch meniscectomy technique', 'একবারে বড় নয় — ছোট ছোট কামড়ে কাটুন, বারবার Probe দিয়ে দেখুন কতটুকু বাকি।'],
   ['Bucket-handle পুরো টুকরা বের করা', 'bucket handle meniscus fragment removal grasper', 'bucket handle meniscectomy removal technique', 'Repair করা না গেলে টুকরার দুই মাথা কেটে Grasper দিয়ে এক টুকরোয় টেনে বের করুন।']],
  [['MCL pie-crusting', 'MCL pie crusting spinal needle knee', 'MCL pie crusting technique knee arthroscopy', 'বাইরে থেকে সুই দিয়ে MCL-এর গভীর আঁশে কয়েকটা ছোট ফুটো — রাবারের বেল্ট একটু ঢিলে করার মত। ভেতরের ঘরে একটু বেশি জায়গা হয়।'],
   ['অপারেশনের পর ভর দেওয়া', 'after partial meniscectomy weight bearing', 'after knee arthroscopy meniscectomy recovery exercises', 'Meniscectomy-তে কোনো সেলাই নেই যা খুলে যাবে — তাই সাথে সাথে ভর দিয়ে হাঁটা যায়।']],
],

});
