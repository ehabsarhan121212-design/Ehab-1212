(function () {
  const cfg = window.TIDYBOXHUB_CONFIG || { downloads: {}, checkout: {} };

  // Capture UTM launch attribution (Product Hunt / Show HN / Reddit)
  (function captureUtmParams() {
    try {
      const params = new URLSearchParams(window.location.search);
      const utmKeys = ["utm_source", "utm_medium", "utm_campaign", "utm_content"];
      const stored = JSON.parse(sessionStorage.getItem("tidyboxhub_utm") || "{}");
      let changed = false;
      utmKeys.forEach((k) => {
        const v = params.get(k);
        if (v) {
          stored[k] = v;
          changed = true;
        }
      });
      if (changed) sessionStorage.setItem("tidyboxhub_utm", JSON.stringify(stored));
    } catch (_e) {}
  })();

  function appendUtm(url) {
    try {
      const stored = JSON.parse(sessionStorage.getItem("tidyboxhub_utm") || "{}");
      const entries = Object.entries(stored);
      if (!entries.length) return url;
      const u = new URL(url, window.location.href);
      entries.forEach(([k, v]) => {
        if (!u.searchParams.has(k)) u.searchParams.set(k, v);
      });
      return u.toString();
    } catch (_e) {
      return url;
    }
  }

  const I18N = {
    en: {
      page_title: "TidyBoxHub — Private File Engineering & Offline PDF Studio",
      nav_features: "Features",
      nav_compare: "Compare",
      nav_downloads: "Downloads",
      nav_pricing: "Pricing",
      nav_faq: "FAQ",
      nav_account: "Account",
      nav_signin: "Sign In",
      nav_cta: "Download",
      hero_badge: "100% Local-First • Zero Cloud Uploads",
      hero_title_1: "Organize every folder.",
      hero_title_2: "Keep every file private.",
      hero_subtitle:
        "One fast desktop and mobile engine that unifies smart sorting rules, exact & visual photo deduplication, and offline PDF automation across macOS, Windows, and Android.",
      hero_cta_primary: "Download Free",
      hero_cta_secondary: "Lifetime License — $49.99",
      m1_label: "Uploaded to any server",
      m2_label: "Preview before disk writes",
      m3_label: "Full Undo Journal",
      sim_title: "Interactive Demo • ~/Downloads",
      sim_btn_chaos: "1. Unsorted",
      sim_btn_dry: "2. Dry-Run",
      sim_btn_clean: "3. Organized",
      sim_action_btn: "Run Dry-Run →",
      feat_kicker: "Built for Precision",
      feat_title: "Four paid utilities unified in one local engine",
      feat_subtitle: "Replace scattered folder organizers, duplicate photo finders, and cloud PDF subscriptions with one consistent workflow.",
      f1_title: "Byte-Exact SHA-256 / BLAKE2b",
      f1_desc: "Three-stage hashing pipeline (File Size, 8KB Partial Hash, Full Hash) detects exact duplicates regardless of filename.",
      f2_title: "Visual Photo Similarity (dHash)",
      f2_desc: "Perceptual 64-bit dHash catches resized and re-compressed duplicates while automatically preserving the highest-resolution original.",
      f3_title: "Offline PDF Automation",
      f3_desc: "Pick a single PDF for instant UTF-8 text extraction or batch merge folders locally with zero upload limits.",
      f4_title: "Smart Sort & Portable JSON Rules",
      f4_desc: "Auto-classify legal documents, IDs, and media, or share priority-ordered JSON rule packs across Mac, Windows, and Android.",
      f5_title: "Dry-Run + 1-Click Undo Journal",
      f5_desc: "Inspect every planned file move, merge, or deletion before execution, backed by a persistent one-click restore log.",
      f6_title: "Native Reliability Across OS",
      f6_desc: "Unlike browser apps blocked by Safari and Firefox, our native desktop and Android SAF apps run reliably on 100% of devices.",
      cmp_kicker: "Transparent Comparison",
      cmp_title: "How TidyBoxHub stacks up",
      cmp_subtitle: "A direct comparison against leading desktop organizers and cloud PDF suites.",
      cmp_col_feat: "Capability / Privacy",
      cmp_r1: "100% Local Processing (Zero Cloud)",
      cmp_r2: "Dry-Run Preview + 1-Click Undo",
      cmp_r3: "Visual Photo Similarity (dHash)",
      cmp_r4: "Offline PDF Merge & Text Extract",
      cmp_r5: "Supported Platforms",
      cmp_r6: "One-Time Lifetime Option",
      cmp_100: "Yes (100%)",
      cmp_yes: "Yes",
      cmp_no: "No",
      cmp_cloud: "Cloud Upload",
      cmp_yes_both: "Both Included",
      cmp_no_preview: "No Preview",
      cmp_no_rules: "No Sort Rules",
      cmp_mac_only: "Mac Only",
      cmp_win_only: "Windows Only",
      cmp_all_os: "Mac + Win + Android",
      cmp_web_cloud: "Web / Cloud",
      cmp_daily_limit: "Task / Size Caps",
      cmp_life_tidy: "$49.99 (3 devices)",
      cmp_life_fj: "$50 (Windows)",
      cmp_life_hazel: "$42 (Mac only)",
      cmp_life_cmm: "$89.95 (1 major ver.)",
      cmp_sub_only: "Subscription Only",
      dl_kicker: "Native Installers",
      dl_title: "Download TidyBoxHub for every device",
      dl_subtitle: "Fast native performance offline without browser file-picker restrictions.",
      dl_mac_title: "TidyBoxHub for Mac",
      dl_mac_desc: "Native macOS bundle (TidyBoxHub.dmg) with offline PyMuPDF processing and Finder integration.",
      dl_mac_btn: "Download .DMG",
      dl_win_title: "TidyBoxHub for Windows",
      dl_win_desc: "Single-file TidyBoxHub.exe with Windows long-path support and multi-folder automation.",
      dl_win_btn: "Download .EXE",
      dl_and_title: "TidyBoxHub for Android",
      dl_and_desc: "Material 3 Jetpack Compose app with bilingual UI and zero-permission Storage Access Framework.",
      dl_and_btn: "Get on Android",
      price_kicker: "Simple, Transparent Pricing",
      price_title: "Start free, or own it forever for $49.99",
      price_subtitle: "Desktop checkout managed by Paddle (Merchant of Record) with global VAT/GST handling built in.",
      bill_annual: "Annual",
      bill_monthly: "Monthly",
      bill_save: "Save 53% with Annual ($44.99/yr)",
      p1_name: "Free",
      p1_tag: "No harsh 2-task daily limit",
      p1_period: "forever",
      p1_f1: "Basic cleanup & exact dedup",
      p1_f2: "Reasonable PDF file size cap",
      p1_f3: "1 custom sorting rule",
      p1_f4: "Full Dry-Run preview included",
      p1_cta: "Download Free",
      p2_badge: "Most Popular",
      p2_name: "Pro",
      p2_tag: "Lower than Smallpdf & Sortio",
      p2_period_year: "/ year ($3.75/mo)",
      p2_period_month: "/ month",
      p2_f1: "Unlimited rules & folder batches",
      p2_f2: "Visual dHash duplicate photo finder",
      p2_f3: "Batch PDF merge & UTF-8 extract",
      p2_f4: "JSON rule import/export sync",
      p2_f5: "Covers Mac + Windows + Android",
      p2_cta: "Upgrade to Pro",
      p3_name: "Lifetime",
      p3_tag: "One-time desktop ownership",
      p3_period: "one-time",
      p3_f1: "Permanent key for 2–3 devices",
      p3_f2: "Works on Windows & macOS",
      p3_f3: "All Pro tools, zero recurring fees",
      p3_f4: "Minor updates for current version",
      p3_cta: "Buy Lifetime — $49.99",
      p4_name: "Team & Legal",
      p4_tag: "For law, medical & finance teams",
      p4_period: "/ user / mo ($39/yr)",
      p4_f1: "Centralized license management",
      p4_f2: "100% local zero-upload compliance",
      p4_f3: "Official B2B invoicing via Paddle",
      p4_f4: "Priority support & shared JSON packs",
      p4_cta: "Choose Team",
      faq_kicker: "FAQ",
      faq_title: "Clear answers on privacy & licensing",
      faq1_q: "Why ship native Mac, Windows, and Android apps instead of a browser-only tool?",
      faq1_a: "Safari and Firefox block direct folder access APIs (showDirectoryPicker), leaving roughly 23% of browser users unsupported. Native apps run reliably offline for 100% of users.",
      faq2_q: "Do my sensitive PDFs or photos ever leave my device?",
      faq2_a: "Never. Hashing, perceptual dHash photo comparison, PDF merging/extraction, and file sorting execute 100% locally on your CPU with zero server uploads.",
      faq3_q: "What is the difference between Pro Annual and Lifetime ($49.99)?",
      faq3_a: "Lifetime ($49.99 one-time) grants permanent ownership of the current major release on 2–3 personal Windows or Mac devices, while Pro includes ongoing upgrades across desktop and mobile.",
      faq4_q: "How do Dry-Run and the Undo Journal protect my folders?",
      faq4_a: "Dry-Run shows a complete preview of every planned move, merge, or deletion before touching disk, and every move batch is recorded in a local Undo Journal for 1-click restoration.",
      foot_account: "Account Portal",
      foot_privacy: "Privacy Policy",
      foot_terms: "Terms of Service",
      foot_refund: "Refund Policy",
      foot_contact: "Contact",
      foot_copy: "© 2026 TidyBoxHub. All rights reserved.",
      modal_close: "Close",
      modal_dl_title: "Configure Release URL",
      modal_dl_body: "Add your release URL in web/config.js to enable direct download for:",
      modal_pay_title: "Connect Paddle Checkout",
      modal_pay_body: "Add your Paddle checkout link in web/config.js to activate purchases for:"
    },
    ar: {
      page_title: "TidyBoxHub — هندسة الملفات الذكية ومعالجة PDF محلياً",
      nav_features: "المزايا",
      nav_compare: "المقارنة",
      nav_downloads: "التحميل",
      nav_pricing: "الأسعار",
      nav_faq: "الأسئلة",
      nav_account: "الحساب",
      nav_signin: "دخول",
      nav_cta: "حمّل التطبيق",
      hero_badge: "معالجة محلية 100% • صفر رفع للسحابة",
      hero_title_1: "رتّب كل مجلد.",
      hero_title_2: "واحفظ خصوصية كل ملف.",
      hero_subtitle:
        "محرك محلي فائق السرعة يجمع قواعد الفرز الذكية، كشف التكرارات والصور المتشابهة بصرياً، ومعالجة PDF الكاملة على Mac وWindows وAndroid دون اتصال.",
      hero_cta_primary: "تنزيل مجاني",
      hero_cta_secondary: "رخصة مدى الحياة — $49.99",
      m1_label: "بيانات تُرفع لأي خادم",
      m2_label: "معاينة قبل تعديل القرص",
      m3_label: "سجل تراجع فوري كامل",
      sim_title: "محاكاة تفاعلية • ~/Downloads",
      sim_btn_chaos: "1. قبل التنظيم",
      sim_btn_dry: "2. معاينة Dry-Run",
      sim_btn_clean: "3. بعد التنظيم",
      sim_action_btn: "تشغيل المعاينة ←",
      feat_kicker: "مصمم للدقة",
      feat_title: "أربع أدوات مدفوعة في محرك محلي واحد",
      feat_subtitle: "استغنِ عن تشتت برامج التنظيم وكشف التكرارات ومواقع PDF السحابية المكلفة.",
      f1_title: "تطابق تام SHA-256 / BLAKE2b",
      f1_desc: "فحص ثلاثي المراحل (الحجم، بصمة 8KB الجزئية، البصمة الكاملة) لاكتشاف التكرارات الحقيقية مهما تغير الاسم.",
      f2_title: "كشف الصور المتشابهة بصرياً (dHash)",
      f2_desc: "تقنية dHash تلتقط الصور المضغوطة والمعاد إرسالها مع الإبقاء تلقائياً على النسخة ذات الدقة الأعلى.",
      f3_title: "أتمتة PDF دون إنترنت",
      f3_desc: "اختر ملف PDF فردياً لاستخراج النص UTF-8 فوراً أو ادمج المجلدات محلياً دون حدود رفع.",
      f4_title: "فرز ذكي وقواعد JSON متزامنة",
      f4_desc: "تصنيف تلقائي للمستندات القانونية والهويات والميديا، مع مشاركة قواعد الأولوية بصيغة JSON عبر كل أجهزتك.",
      f5_title: "معاينة Dry-Run + تراجع بضغطة واحدة",
      f5_desc: "راجع كل عملية نقل أو دمج أو حذف قبل التنفيذ، مع سجل تراجع دائم لاستعادة الملفات فوراً.",
      f6_title: "موثوقية أصلية تتجاوز قيود المتصفح",
      f6_desc: "على عكس مواقع الويب التي يحجبها Safari وFirefox، تعمل تطبيقاتنا الأصلية بموثوقية 100% على كل الأجهزة.",
      cmp_kicker: "مقارنة شفافة",
      cmp_title: "كيف تتفوق TidyBoxHub على المنافسين",
      cmp_subtitle: "مقارنة مباشرة أمام أشهر برامج التنظيم وأدوات الـ PDF العالمية.",
      cmp_col_feat: "الميزة / الخصوصية",
      cmp_r1: "معالجة محلية 100% (صفر سحابة)",
      cmp_r2: "معاينة Dry-Run + تراجع فوري",
      cmp_r3: "كشف الصور المتشابهة بصرياً (dHash)",
      cmp_r4: "دمج واستخراج PDF دون إنترنت",
      cmp_r5: "المنصات المدعومة",
      cmp_r6: "خيار الشراء مدى الحياة",
      cmp_100: "نعم (100%)",
      cmp_yes: "نعم",
      cmp_no: "لا",
      cmp_cloud: "رفع سحابي",
      cmp_yes_both: "الاثنان معاً",
      cmp_no_preview: "بلا معاينة",
      cmp_no_rules: "بلا قواعد فرز",
      cmp_mac_only: "ماك فقط",
      cmp_win_only: "ويندوز فقط",
      cmp_all_os: "Mac + Win + Android",
      cmp_web_cloud: "ويب / سحابة",
      cmp_daily_limit: "حد مهام / حجم",
      cmp_life_tidy: "$49.99 (3 أجهزة)",
      cmp_life_fj: "$50 (ويندوز)",
      cmp_life_hazel: "$42 (ماك فقط)",
      cmp_life_cmm: "$89.95 (إصدار واحد)",
      cmp_sub_only: "اشتراك فقط",
      dl_kicker: "مثبتات أصلية",
      dl_title: "حمّل TidyBoxHub لجميع أجهزتك",
      dl_subtitle: "أداء محلي سريع دون إنترنت ودون قيود متصفحات الويب.",
      dl_mac_title: "TidyBoxHub لنظام Mac",
      dl_mac_desc: "حزمة أصلية (TidyBoxHub.dmg) تعمل محلياً مع محرك PyMuPDF وتكامل Finder.",
      dl_mac_btn: "تحميل .DMG",
      dl_win_title: "TidyBoxHub لنظام Windows",
      dl_win_desc: "ملف واحد TidyBoxHub.exe يدعم المسارات الطويلة ومعالجة المجلدات المتعددة.",
      dl_win_btn: "تحميل .EXE",
      dl_and_title: "TidyBoxHub لنظام Android",
      dl_and_desc: "تطبيق Jetpack Compose بواجهة عربية وإنجليزية مع صلاحيات SAF الآمنة تماماً.",
      dl_and_btn: "احصل عليه لأندرويد",
      price_kicker: "تسعير واضح وعادل",
      price_title: "ابدأ مجاناً، أو امتلكه مدى الحياة بـ $49.99",
      price_subtitle: "إدارة مدفوعات سطح المكتب عبر Paddle (Merchant of Record) لضمان الامتثال الضريبي العالمي.",
      bill_annual: "سنوي",
      bill_monthly: "شهري",
      bill_save: "وفّر 53% مع السنوي ($44.99/سنة)",
      p1_name: "المجانية",
      p1_tag: "دون حد يومي صارم لمهمتين",
      p1_period: "للأبد",
      p1_f1: "تنظيف أساسي وتطابق تام",
      p1_f2: "حد معقول لحجم ملفات PDF",
      p1_f3: "قاعدة فرز مخصصة واحدة",
      p1_f4: "معاينة كاملة Dry-Run",
      p1_cta: "تحميل مجاني",
      p2_badge: "الأكثر طلباً",
      p2_name: "الاحترافية (Pro)",
      p2_tag: "أقل سعراً من Smallpdf وSortio",
      p2_period_year: "/ سنة ($3.75/شهر)",
      p2_period_month: "/ شهر",
      p2_f1: "قواعد فرز ومجلدات غير محدودة",
      p2_f2: "كشف الصور المتشابهة dHash",
      p2_f3: "دمج واستخراج PDF بالدفعات",
      p2_f4: "استيراد/تصدير قواعد JSON",
      p2_f5: "يشمل Mac وWindows وAndroid",
      p2_cta: "اشترك في Pro",
      p3_name: "مدى الحياة",
      p3_tag: "ملكية دائمة لسطح المكتب",
      p3_period: "لمرة واحدة",
      p3_f1: "مفتاح دائم لـ 2–3 أجهزة",
      p3_f2: "يعمل على Windows وmacOS",
      p3_f3: "كل مزايا Pro بلا اشتراك شهري",
      p3_f4: "تحديثات فرعية للإصدار الحالي",
      p3_cta: "اشترِ مدى الحياة — $49.99",
      p4_name: "الفرق والقانوني",
      p4_tag: "لمكاتب المحاماة والمالية والطب",
      p4_period: "/ مستخدم / شهر ($39/سنة)",
      p4_f1: "إدارة تراخيص مركزية للفريق",
      p4_f2: "امتثال محلي 100% بلا رفع سحابي",
      p4_f3: "فواتير B2B رسمية عبر Paddle",
      p4_f4: "دعم أولوي وحزم JSON مشتركة",
      p4_cta: "خطة الشركات",
      faq_kicker: "الأسئلة الشائعة",
      faq_title: "إجابات واضحة حول الخصوصية والتراخيص",
      faq1_q: "لماذا تقدمون تطبيقات أصلية لـ Mac وWindows وAndroid بدلاً من تطبيق ويب فقط؟",
      faq1_a: "متصفحات Safari وFirefox تحجب واجهات الوصول المباشر للمجلدات، ما يترك 23% من المستخدمين بلا دعم؛ أما تطبيقاتنا الأصلية فتعمل بموثوقية 100% دون إنترنت.",
      faq2_q: "هل تغادر مستنداتي الحساسة أو صوري جهازي؟",
      faq2_a: "أبداً. جميع عمليات التجزئة، مقارنة الصور dHash، ودمج واستخراج PDF تتم 100% على معالج جهازك دون أي رفع سحابي.",
      faq3_q: "ما الفرق بين اشتراك Pro السنوي ورخصة مدى الحياة ($49.99)؟",
      faq3_a: "رخصة مدى الحياة ($49.99 دفعة واحدة) تمنحك ملكية دائمة للإصدار الحالي على 2–3 أجهزة Windows أو Mac، بينما تشمل Pro التحديثات المستمرة لجميع المنصات.",
      faq4_q: "كيف تحمي ميزة Dry-Run وسجل التراجع مجلداتي؟",
      faq4_a: "تعرض Dry-Run خطة كاملة لكل عملية نقل أو دمج أو حذف قبل المساس بالقرص، ويُحفظ كل نقل في سجل تراجع محلي للاستعادة بضغطة واحدة.",
      foot_account: "بوابة الحساب",
      foot_privacy: "سياسة الخصوصية",
      foot_terms: "شروط الاستخدام",
      foot_refund: "سياسة الاسترداد",
      foot_contact: "تواصل معنا",
      foot_copy: "© 2026 TidyBoxHub. جميع الحقوق محفوظة.",
      modal_close: "إغلاق",
      modal_dl_title: "إعداد رابط التحميل",
      modal_dl_body: "أضف رابط الإصدار في ملف web/config.js لتفعيل التحميل المباشر لـ:",
      modal_pay_title: "ربط بوابة الدفع Paddle",
      modal_pay_body: "أضف رابط الدفع من Paddle في ملف web/config.js لتفعيل الشراء لـ:"
    }
  };

  const SIM_STATES = {
    chaos: {
      progress: "18%",
      enStatus: "4 unsorted files • 1 visual duplicate • 410 KB reclaimable",
      arStatus: "4 ملفات غير منظمة • تكرار بصري مكتشف • 410 KB قابلة للتوفير",
      enNext: "Run Dry-Run →",
      arNext: "شغّل Dry-Run ←",
      nextStep: "dryrun",
      items: [
        { name: "Employment_Contract_2026.pdf", subEn: "Loose in Downloads/", subAr: "في المجلد العشوائي", badgeEn: "PDF", badgeAr: "PDF", cls: "" },
        { name: "IMG_8841_Original.jpg", subEn: "4032×3024 • 4.2 MB", subAr: "4032×3024 • 4.2 MB", badgeEn: "JPG", badgeAr: "JPG", cls: "" },
        { name: "IMG_8841_Compressed.jpg", subEn: "1280×960 • 410 KB", subAr: "1280×960 • 410 KB", badgeEn: "JPG", badgeAr: "JPG", cls: "" },
        { name: "Signed_Affidavit_Scan.pdf", subEn: "Unindexed legal scan", subAr: "مسح قانوني غير مفروز", badgeEn: "PDF", badgeAr: "PDF", cls: "" }
      ]
    },
    dryrun: {
      progress: "62%",
      enStatus: "Dry-Run: 0 disk writes • Review planned actions",
      arStatus: "Dry-Run: صفر تعديلات بعد • راجع الخطة المقترحة",
      enNext: "Execute Plan ✓",
      arNext: "تنفيذ الخطة ✓",
      nextStep: "clean",
      items: [
        { name: "Employment_Contract_2026.pdf", subEn: "Plan -> Move to Legal_and_IDs/", subAr: "خطة ← نقل إلى Legal_and_IDs/", badgeEn: "MOVE", badgeAr: "نقل", cls: "organized" },
        { name: "IMG_8841_Original.jpg", subEn: "Plan -> Keep highest resolution", subAr: "خطة ← إبقاء الدقة الأعلى", badgeEn: "KEEP", badgeAr: "احتفاظ", cls: "organized" },
        { name: "IMG_8841_Compressed.jpg", subEn: "97% dHash visual match -> Delete", subAr: "تطابق بصري 97% dHash ← حذف", badgeEn: "97% MATCH", badgeAr: "تطابق 97%", cls: "duplicate" },
        { name: "Signed_Affidavit_Scan.pdf", subEn: "Plan -> Merge + Extract UTF-8 TXT", subAr: "خطة ← دمج + استخراج نص TXT", badgeEn: "PDF+TXT", badgeAr: "PDF+TXT", cls: "organized" }
      ]
    },
    clean: {
      progress: "100%",
      enStatus: "Done in 0.4s • 410 KB reclaimed • Undo ready",
      arStatus: "اكتمل خلال 0.4 ثانية • تم توفير 410 KB • التراجع جاهز",
      enNext: "Replay Demo ↺",
      arNext: "إعادة العرض ↺",
      nextStep: "chaos",
      items: [
        { name: "Legal_and_IDs/ (2 PDFs)", subEn: "Indexed + UTF-8 text extracted", subAr: "مفروز + نص UTF-8 مستخرج", badgeEn: "SORTED", badgeAr: "مفروز", cls: "organized" },
        { name: "Media_and_Scans/IMG_8841_Original.jpg", subEn: "4032×3024 original preserved", subAr: "تم حفظ الدقة الأصلية فقط", badgeEn: "ORIGINAL", badgeAr: "الأصل", cls: "organized" },
        { name: "TidyBoxHub_Merged.pdf", subEn: "Merged locally (0 bytes uploaded)", subAr: "مدمج محلياً (صفر رفع)", badgeEn: "MERGED", badgeAr: "مدمج", cls: "organized" },
        { name: "Undo_Journal/batch_9a4f.json", subEn: "1-Click Undo checkpoint saved", subAr: "نقطة تراجع محفوظة", badgeEn: "UNDO READY", badgeAr: "تراجع جاهز", cls: "duplicate" }
      ]
    }
  };

  let savedLang = null;
  try {
    savedLang = localStorage.getItem("tidyboxhub_lang");
  } catch (_e) {}
  let currentLang = savedLang === "ar" || savedLang === "en" ? savedLang : (cfg.defaultLanguage === "ar" ? "ar" : "en");
  let billingMode = "annual";
  let currentSim = "chaos";

  function renderSimulator(mode) {
    currentSim = mode;
    const data = SIM_STATES[mode];
    const listEl = document.getElementById("simList");
    const statusEl = document.getElementById("simStatusText");
    const nextBtn = document.getElementById("simNextBtn");
    const fillEl = document.getElementById("simProgressFill");
    if (!listEl || !data) return;

    document.querySelectorAll(".sim-tab").forEach((b) => {
      b.classList.toggle("active", b.getAttribute("data-sim") === mode);
    });

    if (fillEl) fillEl.style.width = data.progress;

    listEl.innerHTML = data.items
      .map(
        (item, idx) => `
      <div class="sim-file ${item.cls}" style="animation-delay:${idx * 55}ms">
        <div>
          <strong class="mono" style="font-size:0.82rem; color:#fafafa;">${item.name}</strong>
          <div style="font-size:0.76rem; color:#a1a1aa;">${currentLang === "ar" ? item.subAr : item.subEn}</div>
        </div>
        <span class="sim-badge">${currentLang === "ar" ? item.badgeAr : item.badgeEn}</span>
      </div>`
      )
      .join("");

    if (statusEl) statusEl.textContent = currentLang === "ar" ? data.arStatus : data.enStatus;
    if (nextBtn) {
      nextBtn.textContent = currentLang === "ar" ? data.arNext : data.enNext;
      nextBtn.setAttribute("data-next-sim", data.nextStep);
    }
  }

  function applyLanguage(lang) {
    currentLang = lang;
    try {
      localStorage.setItem("tidyboxhub_lang", lang);
    } catch (_e) {}

    const dict = I18N[lang];
    document.documentElement.lang = lang;
    document.documentElement.dir = lang === "ar" ? "rtl" : "ltr";

    const toggleLabel = document.getElementById("langToggleLabel");
    if (toggleLabel) toggleLabel.textContent = lang === "ar" ? "EN" : "العربية";

    document.querySelectorAll("[data-i18n]").forEach((el) => {
      const key = el.getAttribute("data-i18n");
      if (dict[key]) el.textContent = dict[key];
    });

    updateProPrice();
    renderSimulator(currentSim);
  }

  function updateProPrice() {
    const amountEl = document.getElementById("proPriceAmount");
    const periodEl = document.getElementById("proPricePeriod");
    const dict = I18N[currentLang];
    if (!amountEl || !periodEl) return;

    if (billingMode === "annual") {
      amountEl.textContent = "$44.99";
      periodEl.textContent = dict.p2_period_year;
    } else {
      amountEl.textContent = "$7.99";
      periodEl.textContent = dict.p2_period_month;
    }
  }

  function openHelperModal(title, body, codeSnippet) {
    const modal = document.getElementById("setupModal");
    document.getElementById("modalTitle").textContent = title;
    document.getElementById("modalBody").textContent = body;
    document.getElementById("modalCode").textContent = codeSnippet;
    modal.classList.add("open");
  }

  // Scroll progress bar + reveal observer
  window.addEventListener("scroll", () => {
    const bar = document.getElementById("scrollProgress");
    if (!bar) return;
    const h = document.documentElement;
    const max = h.scrollHeight - h.clientHeight;
    bar.style.width = max > 0 ? `${(h.scrollTop / max) * 100}%` : "0%";
  }, { passive: true });

  const revealEls = document.querySelectorAll("[data-reveal]");
  if ("IntersectionObserver" in window) {
    const io = new IntersectionObserver((entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          entry.target.classList.add("revealed");
          io.unobserve(entry.target);
        }
      });
    }, { threshold: 0.12 });
    revealEls.forEach((el) => io.observe(el));
  } else {
    revealEls.forEach((el) => el.classList.add("revealed"));
  }

  document.getElementById("langToggleBtn")?.addEventListener("click", () => {
    applyLanguage(currentLang === "ar" ? "en" : "ar");
  });

  document.getElementById("billAnnualBtn")?.addEventListener("click", () => {
    billingMode = "annual";
    document.getElementById("billAnnualBtn").classList.add("active");
    document.getElementById("billMonthlyBtn").classList.remove("active");
    updateProPrice();
  });

  document.getElementById("billMonthlyBtn")?.addEventListener("click", () => {
    billingMode = "monthly";
    document.getElementById("billMonthlyBtn").classList.add("active");
    document.getElementById("billAnnualBtn").classList.remove("active");
    updateProPrice();
  });

  document.querySelectorAll(".sim-tab").forEach((btn) => {
    btn.addEventListener("click", () => renderSimulator(btn.getAttribute("data-sim")));
  });

  document.getElementById("simNextBtn")?.addEventListener("click", (e) => {
    const next = e.currentTarget.getAttribute("data-next-sim") || "dryrun";
    renderSimulator(next);
  });

  function resolveGithubRepo() {
    if (cfg.githubRepo && cfg.githubRepo.trim()) return cfg.githubRepo.trim();
    const host = window.location.hostname || "";
    if (host.endsWith(".github.io")) {
      const owner = host.split(".")[0];
      const seg = (window.location.pathname || "/").split("/").filter(Boolean)[0];
      if (owner && seg) return `${owner}/${seg}`;
    }
    return "";
  }

  function resolveDownloadUrl(platform) {
    const direct = (cfg.downloads && cfg.downloads[platform]) || "";
    if (direct.trim()) return direct.trim();
    const repo = resolveGithubRepo();
    if (!repo) return "";
    const assetMap = {
      macos: "TidyBoxHub.dmg",
      windows: "TidyBoxHub.exe",
      android: "TidyBoxHub-android.apk"
    };
    const asset = assetMap[platform];
    return asset ? `https://github.com/${repo}/releases/latest/download/${asset}` : "";
  }

  document.querySelectorAll("[data-download]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const platform = btn.getAttribute("data-download");
      const url = resolveDownloadUrl(platform);
      if (url) {
        window.open(appendUtm(url), "_blank", "noopener,noreferrer");
      } else {
        const dict = I18N[currentLang];
        const names = {
          macos: "TidyBoxHub.dmg (macOS)",
          windows: "TidyBoxHub.exe (Windows)",
          android: "TidyBoxHub-android.apk (Android)"
        };
        openHelperModal(
          dict.modal_dl_title,
          `${dict.modal_dl_body} ${names[platform] || platform}`,
          `// Set your GitHub repository in web/config.js:\ngithubRepo: "YOUR_GITHUB_USER/YOUR_REPO"`
        );
      }
    });
  });

  document.querySelectorAll("[data-checkout]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const plan = btn.getAttribute("data-checkout");
      const key = plan === "pro" ? (billingMode === "annual" ? "proAnnual" : "proMonthly") : plan;
      const url = (cfg.checkout && cfg.checkout[key]) || "";
      if (url.trim()) {
        window.open(appendUtm(url), "_blank", "noopener,noreferrer");
      } else {
        const dict = I18N[currentLang];
        openHelperModal(
          dict.modal_pay_title,
          `${dict.modal_pay_body} ${key}`,
          `checkout: {\n  ${key}: "https://buy.paddle.com/product/..."\n}`
        );
      }
    });
  });

  document.querySelectorAll(".faq-question").forEach((btn) => {
    btn.addEventListener("click", () => btn.closest(".faq-item")?.classList.toggle("open"));
  });

  document.getElementById("modalCloseBtn")?.addEventListener("click", () => {
    document.getElementById("setupModal")?.classList.remove("open");
  });
  document.getElementById("setupModal")?.addEventListener("click", (e) => {
    if (e.target === e.currentTarget) e.currentTarget.classList.remove("open");
  });

  if (cfg.supportEmail) {
    const mail = document.getElementById("supportMailLink");
    if (mail) mail.href = `mailto:${cfg.supportEmail}`;
  }

  applyLanguage(currentLang);
})();
