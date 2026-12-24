# Smart Savings — مراجعة تقنية وخطة تطوير

مراجعة static للـ source الموجود فـ branch `arena/6378042e-smart-savings-android` (ماشي audit أمني كامل، وما شغلتش التطبيق على جهاز حقيقي). الهدف هو نرتبو المخاطر قبل ما نزيدو features.

## الخلاصة

التطبيق عندو أساس مزيان: Kotlin/Compose، Room محلي، OCR، SMS import، ديون، Drive/Sheets، ومجموعة ديال أدوات التحليل. ولكن الأولوية دابا ماشي AI Chat؛ الأولوية هي **الثقة فالأرقام، حماية البيانات، اختبارات، وتجربة الاستخدام**. أي غلطة فـ الرصيد أو restore كتضر أكثر من نقص feature جديدة.

## مشاكل / مخاطر خاصها الأولوية

### P0 — خاص يتدار قبل release

1. **API key منشور فـ `README.md`**: فيه Google API key ظاهر بشكل مباشر. حتى إلا كان key ديال Android، خاص يتراجع restriction ديالو فـ Google Cloud (package + SHA-1 + APIs اللازمة فقط)، ويتدار rotate إلا كان صالح ومفتوح. ما نعاودوش نكتبو القيمة فـ docs أو issues. كذلك خاص نشوفو واش إعدادات المشروع كتعتمد عليه فعلاً.
2. **استرجاع JSON ماشي atomic** (`Repository.importJson`) : كيمسح الجداول ومن بعد كيعمرهم وحدة بوحدة بلا transaction. إلا JSON خاسر أو وقع exception فالنص، ممكن تبقى قاعدة البيانات ناقصة. خاص validation للـ schema والمبالغ، ثم import كامل داخل Room transaction، مع backup/rollback أو تأكيد المستخدم قبل الاستبدال.
3. **تعارضات المزامنة ممكن تضيع آخر التعديلات**: المزامنة كتقارن revision عامة فقط، وما كاينش merge على مستوى السجلات/الحقول؛ جوج أجهزة يقدرو يبدلو نفس revision أو يرسلو بسرعة. خاص اختبار سيناريوهات جوج أجهزة، ومعرّفات ثابتة للسجلات، conflict policy واضحة، وعرض آخر نسخة قبل overwrite.
4. **البيانات المالية ونسخ النظام**: الـ Manifest فيه `allowBackup="true"`. راجع Android backup/data-extraction rules باش ما يتنسخوش معلومات مالية أو إعدادات سرية بلا اختيار واعي، ووضّح للمستخدم شنو كيتخزن محلياً وفـ Drive/Sheets.

### P1 — صحة الحسابات وتجربة المستخدم

5. **Round-up savings غير متوازن** (`Repository.addExpense`): كيضيف الفرق للادخار عند إضافة مصروف، ولكن حذف المصروف ما كيرجعش مبلغ التقريب، وتعديل المصروف غير ظاهر كمسار متكامل. حوّل round-up لسجل/عملية مستقلة مرتبطة بالمصروف، ودير reversal عند الحذف أو التعديل.
6. **المبالغ مخزنة كـ `Double`** (`Entities.kt`): floating-point يقدر يسبب كسور غير متوقعة فالحساب. استعمل minor units كـ `Long` (مثلاً سنتيم/وحدة فرعية) أو decimal مضبوط، ووحّد قواعد التقريب والعرض. خاص migration واختبارات قبل التبديل.
7. **التكرار الشهري محسوب تقريباً بـ 30 يوم** فـ `Repository.processRecurringExpenses` و`CashflowForecast`؛ هادشي كيزيح مواعيد الأداء ديال الكراء/الاشتراك مع الوقت، وكيخطأ فـ فبراير والشهور ديال 31 يوم. استعمل `java.time` وfrequency واضحة (شهرياً فنهار كذا، آخر نهار، كل أسبوع...)، مع idempotency حتى ما يتكرر حتى مصروف.
8. **توقعات Dashboard محدودة**: `projectedMonthEnd = dailyAverage * daysInMonth` هو توقع المصروف الشهري، ماشي الرصيد النهائي. خاص الاسم والنص يكونو واضحين، وزيد forecast حقيقي يدمج الدخل، المصاريف المتكررة، والمصاريف المسجلة للمستقبل؛ وبيّن أنه تقدير ماشي رصيد بنكي.
9. **اختيار الميزانية 50/30/20 ماشي مناسب لكل الناس تلقائياً**، خصوصاً مع دخل غير منتظم. خليه اقتراح قابل للتعديل، وخلّي المستخدم يحدد فئات أساسية/ادخار/مرونة حسب ظروفه.
10. **التعديل والتراجع ناقصين**: العمليات المالية خاصها تعديل، حذف مع تأكيد، undo قصير، وسبب/مصدر واضح (manual/SMS/OCR/recurring). ضيف صفحة سجل كاملة مع فلترة بالتاريخ والفئة والمصدر.

### P1 — أمن وخصوصية

11. **PIN مخزن كـ SHA-256 عادي** (`SecureStore`): PIN قصير يمكن يتخمن بسرعة إذا خرج الـ hash من الجهاز. استعمل KDF بملح (PBKDF2/Argon2) أو Android Keystore، قفل تدريجي بعد المحاولات، ومسار استرجاع مفهوم. PIN app lock ماشي تشفير لقاعدة البيانات.
12. **صلاحيات SMS حساسة**: `READ_SMS` و`RECEIVE_SMS` خاصهم يكونو opt-in، برسالة تفسير قبل الطلب، ومع معالجة محلية فقط وحذف/تنظيف hashes. راجع Google Play policy ديال SMS قبل النشر؛ غالباً هاد الصلاحيات عليها شروط صارمة. وفر CSV/OCR/manual كبدائل.
13. **Google Sheets scope واسع** (`spreadsheets`): كيطلب وصول للـ spreadsheets، بينما Drive appData محدود. إلا كان ممكن استعمل أقل صلاحية، وبيّن بوضوح اسم الملف والبيانات اللي غادي تتكتب، وخلي sync اختيارية وقطع الوصول متاح.
14. **النسخ المشفرة اختيارية**: خيار عدم التشفير ممكن يكون default مقبول لسهولة الاستعمال، ولكن خاص تنبيه واضح. العبارة السرية ما خاصهاش تضيع؛ وفر export محلي مشفر وتعليمات استعادة. اختبر تغيير العبارة واستعادة backup على جهاز جديد.

### P2 — جودة المنتج والبنية

15. **ما كايناش ملفات tests ظاهرة** حسب فحص `app/src/test`، رغم وجود خوارزميات مالية كثيرة. أضف اختبارات unit للـ `SalaryCalculator`, `DebtMath`, `CashflowForecast`, `AnomalyDetector`, `HealthScore`, `SmsParser`، واختبارات Room/import وsync.
16. **اللغات مازال ما متناسقاش**: الواجهة فيها نصوص فرنسية/إنجليزية مباشرة ومع موارد عربية-Morocco وفرنسية. خاص توحيد النصوص فـ `strings.xml`، ودعم RTL صحيح، وتجربة فعلية بالعربية والدارجة/الفرنسية.
17. **المزامنة/الأخطاء**: بعض مسارات Drive كتخفي الخطأ (`runCatching`/`getOrNull`). عرض حالة مفهومة للمستخدم، آخر مزامنة، retry، offline state، وحفظ التفاصيل التقنية فـ logs بدون تسريب token أو بيانات مالية.
18. **تصنيف المصروفات بالقواعد محدود**: الكلمات المفتاحية البسيطة تقدر تصنف تاجر مغربي بشكل غلط. خلّي اقتراح الفئة قابل للتصحيح، وتعلم من التصحيحات محلياً، وخلي `Other` واضح بدل فرض تصنيف.

## Roadmap مقترح

### المرحلة 1 — الثقة (أولوية قصوى)
- إزالة السر من README ومراجعة/تقييد الـ API key.
- إضافة tests للخوارزميات المالية وكتابة سيناريوهات: صفر، مبالغ سالبة/كبيرة، تواريخ حدود الشهر والسنة، timezone، دخل بلا انتظام.
- جعل import/restore ذريّاً والتحقق من JSON قبل الاستبدال.
- معالجة round-up مع الحذف/التعديل، وتحسين التعامل مع التقريب النقدي.
- ضبط backup policy، وتوثيق الخصوصية وطلب SMS بشكل اختياري ومفسّر.

### المرحلة 2 — الأساس المالي اليومي
- Safe-to-spend: المتاح اليوم بعد طرح الفواتير القريبة والميزانية المتبقية، مع شرح طريقة الحساب.
- تقويم cash-flow فيه الدخل، الكراء، الفواتير، الاستحقاقات، والديون.
- أهداف ادخار متعددة (سفر، طوارئ، شراء) مع مساهمة شهرية متوقعة وتاريخ الوصول.
- CSV import/export مضبوط مع preview، اكتشاف التكرار، mapping للأعمدة والعملات.
- تعديل/حذف آمن، إيصالات مربوطة بالمصروف، ومصالحة الرصيد اليدوي.

### المرحلة 3 — تميّز محلي للمغرب
- عملات MAD/EUR وغيرها مع سعر صرف مؤرخ ومصدر واضح؛ ما تبدلش مبالغ تاريخية بصمت.
- فئات مغربية قابلة للتخصيص (قفة، طاكسي، الماء/الضو، إنوي/أورنج، مصروف الدار).
- دعم دخل غير قار، أجرة أسبوعية/يومية، وتوقعات على أساس الدخل السابق.
- تعريب كامل RTL، Darija/French، أرقام وتواريخ مناسبة للمغرب.
- مشاركة ميزانية الأسرة اختيارية مع صلاحيات منفصلة؛ ما تشاركش بيانات الديون الشخصية تلقائياً.

### المرحلة 4 — ذكاء مفيد بدون مبالغة
- تنبيهات اشتراكات ومصاريف شاذة مع زر «صحيح/خطأ» وشرح علاش ظهر التنبيه.
- اقتراحات قابلة للتفسير: «المصاريف فالنقل طلعات 18% على متوسط 3 شهور»، ماشي نصائح مالية قطعية.
- سيناريوهات بسيطة: «إلا زدت 200 درهم شهرياً، شحال نوصل للهدف؟».
- تجنب AI Chat حتى يكون عندنا أرقام صحيحة، خصوصية واضحة، واختبارات؛ أي جواب مالي خاصو يبين مصدره وافتراضاته.

## ترتيب عملي لأول 3 تغييرات

1. **Security pass**: secret README + backup policy + مراجعة SMS/Sheets consent.
2. **Money correctness**: tests + round-up reversal + recurring monthly dates + atomic restore.
3. **User value**: Safe-to-spend + أهداف ادخار متعددة + سجل معاملات قابل للتعديل.

## ملاحظات على المراجعة

- هادي مراجعة للكود والـ configs المتاحة فقط، ماشي اختبار اختراق ولا تحقق من إعدادات Google Cloud / Play Console.
- ما تبدلاتش ملفات التطبيق فهاد المراجعة؛ الملف هادا تقرير وخطة باش نختارو من بعد شنو يتنفذ.

## Follow-up changes implemented on the active branch

- Drive authorization now asks only for the Drive app-data scope, not the broad Sheets scope.
- Backup import validates its envelope and replaces Room data inside a transaction.
- Recreate-backup now uploads and verifies a replacement before attempting to remove the previous file.
- PIN storage now uses per-PIN salt + PBKDF2-HMAC-SHA256, upgrades older SHA-256 PIN hashes after a valid unlock, and applies progressively longer lockouts after repeated failures.
- Biometric unlock no longer treats a missing Activity as a successful authentication; the PIN remains the fallback.
- Added a GitHub Actions Android CI workflow (JDK 17, unit tests, debug APK artifact), plus initial unit tests for salary, debt, and anomaly calculations.
- Updated the default light brand palette towards a restrained emerald/navy premium fintech look.

Still outstanding: Room migration strategy must be designed against real historical schema files before removing destructive fallback; no schema export or migration test fixtures are currently present. Currency precision migration, recurring-date correctness, broader two-device sync tests, and full UI redesign are also not complete. Build/test execution in this workspace remains unverified because no Java runtime/Android SDK is installed.

## v1.3.0 progress on the review

- Reversible round-up ledger (`round_ups` table, unique per expense) with reversal on delete/edit/toggle and a real v2 → v3 Room migration; `exportSchema` enabled.
- Fixed-precision `Money` helper used across balances, forecasts, round-ups and import/export, with documented rounding rules (2 decimals, HALF_UP). A schema move to Long minor units remains future work.
- `BackupValidator` checks the entire JSON envelope (finite amounts, bounds, versions, row caps) before an atomic Room transaction replaces data.
- `allowBackup="false"` plus `data_extraction_rules` / `backup_rules` exclude financial data from system backup; SMS auto-import is opt-in behind an in-app disclosure dialog.
- Projected month-end value relabeled as a spending estimate, not a bank balance.
- Calendar-correct recurring occurrences with deduplication by (date, note, amount) and anchor-time preservation.
- Added unit tests covering money, round-up ledger, recurrence, forecast, backup validation, CSV import, health score, salary, safe-to-spend and SMS parsing.
- Added cash-flow calendar, named savings goals, transaction editing/undo, reconciliation, CSV import preview and EN/FR/AR RTL UI localization.
- Note: CI job execution on GitHub Actions could not be verified from the sandbox (runner infrastructure returned no steps), so build/test verification should be repeated on a machine with JDK 17 + Android SDK 36.
