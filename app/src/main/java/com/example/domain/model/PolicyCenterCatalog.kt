package com.example.domain.model

enum class PolicyCategory(val labelEn: String, val labelAm: String) {
    ALL("All", "ሁሉም"),
    LAW("Federal Law", "የፌዴራል ህግ"),
    PROTOCOL("Handling Protocol", "የአያያዝ ፕሮቶኮል"),
    MERCHANT("Merchant Duty", "የነጋዴ ግዴታ"),
    FAQ("Citizen FAQ", "የዜጎች ጥያቄ")
}

data class FeelLookTiltStep(
    val id: String,
    val stepNumber: Int,
    val badgeEn: String,
    val badgeAm: String,
    val titleEn: String,
    val titleAm: String,
    val summaryEn: String,
    val summaryAm: String,
    val checkPointsEn: List<String>,
    val checkPointsAm: List<String>
)

data class HandlingHabitItem(
    val id: String,
    val titleEn: String,
    val titleAm: String,
    val detailEn: String,
    val detailAm: String
)

data class DenominationBrief(
    val denom: Int,
    val colorNameEn: String,
    val colorNameAm: String,
    val frontMotifEn: String,
    val frontMotifAm: String,
    val tactileMarkEn: String,
    val tactileMarkAm: String
)

data class PolicyDirectiveItem(
    val id: String,
    val category: PolicyCategory,
    val codeRef: String,
    val titleEn: String,
    val titleAm: String,
    val summaryEn: String,
    val summaryAm: String,
    val bulletsEn: List<String>,
    val bulletsAm: List<String>,
    val severityLabelEn: String,
    val severityLabelAm: String
)

data class EncounterProtocolStep(
    val step: Int,
    val titleEn: String,
    val titleAm: String,
    val descEn: String,
    val descAm: String
)

data class AwarenessQuizQuestion(
    val id: Int,
    val questionEn: String,
    val questionAm: String,
    val optionsEn: List<String>,
    val optionsAm: List<String>,
    val correctIndex: Int,
    val explanationEn: String,
    val explanationAm: String,
    val referenceTag: String
)

object PolicyCenterCatalog {

    val feelLookTiltSteps = listOf(
        FeelLookTiltStep(
            id = "step_feel",
            stepNumber = 1,
            badgeEn = "STEP 1 • FEEL",
            badgeAm = "ደረጃ 1 • ይዳብሱ",
            titleEn = "Feel Cotton-Linen Paper & Raised Ink",
            titleAm = "የጥጥ ወረቀቱንና የታተመውን ጽሑፍ ይዳብሱ",
            summaryEn = "Genuine Ethiopian Birr notes are printed on crisp 100% cotton-linen substrate with tactile intaglio ink.",
            summaryAm = "ትክክለኛ የኢትዮጵያ ብር ኖቶች ከንፁህ ጥጥ ወረቀትና ከፍ ብሎ በሚዳሰስ የኢንታግሊዮ ቀለም የታተሙ ናቸው።",
            checkPointsEn = listOf(
                "Run fingertips over 'National Bank of Ethiopia' and large numerals — raised ridges should feel distinct.",
                "Feel the tactile bars along the short edges designed for visually impaired citizens (distinct bar patterns per note).",
                "Paper should feel firm and crisp, never waxy, glossy, or overly limp like standard office paper."
            ),
            checkPointsAm = listOf(
                "'የኢትዮጵያ ብሔራዊ ባንክ' የሚለውን ጽሑፍና ቁጥሮቹን በጣትዎ ይዳብሱ — ጎላ ብሎ የሚሰማ መስመር አለው።",
                "ማየት ለተሳናቸው ዜጎች በኖቱ ጠርዝ ላይ የተሰሩትን የዳሰሳ ምልክቶች ይፈትሹ።",
                "ወረቀቱ ጠንካራና ጥርት ያለ ስሜት ሊኖረው ይገባል፤ እንደ መደበኛ የቢሮ ወረቀት ለስላሳ ወይም የሚያንጸባርቅ አይደለም።"
            )
        ),
        FeelLookTiltStep(
            id = "step_look",
            stepNumber = 2,
            badgeEn = "STEP 2 • LOOK",
            badgeAm = "ደረጃ 2 • ይመልከቱ",
            titleEn = "Hold Up to Light for Watermark & Thread",
            titleAm = "ወደ ብርሃን በመያዝ የውሃ ምልክቱን ይመልከቱ",
            summaryEn = "Backlighting reveals embedded multi-tone watermarks and alignment marks that photocopiers cannot reproduce.",
            summaryAm = "ኖቱን ወደ ብርሃን ሲይዙ በፎቶኮፒ ሊሰሩ የማይችሉ የውሃ ምልክቶችና የመስመር ግጥምጥሞሾች ይታያሉ።",
            checkPointsEn = listOf(
                "Look for the multi-tone portrait watermark and bright electrotype denomination (200 / 100 / 50 / 10).",
                "Verify the embedded security thread forms a continuous dark line with micro-printed 'ETB' when held to light.",
                "Check the see-through registration emblem: front and back fragments align into a complete numeral."
            ),
            checkPointsAm = listOf(
                "ብርሃን ሲያልፍበት የሚታየውን የውሃ ምልክትና ደማቅ የብር መጠን ቁጥር (200 / 100 / 50 / 10) ያረጋግጡ።",
                "በውስጡ ያለው የደህንነት ክር ወደ ብርሃን ሲያዝ ቀጣይነት ያለው ጥቁር መስመርና 'ETB' ጽሑፍ ያሳያል።",
                "የፊትና የኋላ ግማሽ ቁጥሮች ወደ ብርሃን ሲታዩ ሙሉ ቁጥር መሆናቸውን ያረጋግጡ።"
            )
        ),
        FeelLookTiltStep(
            id = "step_tilt",
            stepNumber = 3,
            badgeEn = "STEP 3 • TILT",
            badgeAm = "ደረጃ 3 • ያዘንብሉ",
            titleEn = "Tilt Note for Color-Shift & Iridescent Ink",
            titleAm = "ኖቱን በማዘንበል የቀለም ለውጡን ይመልከቱ",
            summaryEn = "Series 2020 Ethiopian banknotes incorporate optical variable ink and windowed threads that shift color dynamically.",
            summaryAm = "የ2013/2020 ተከታታይ የኢትዮጵያ ብር ኖቶች ሲዘነበሉ ቀለም የሚቀይሩ ክሮችና ልዩ ቀለም አላቸው።",
            checkPointsEn = listOf(
                "Tilt the 200 & 100 ETB note: the windowed metallic thread shifts sharply between gold/yellow and green.",
                "Inspect the iridescent stripe on the back: it shimmers faintly under angled light rather than staying flat.",
                "Verify dual serial numbers (horizontal & vertical) match identically with crisp typography."
            ),
            checkPointsAm = listOf(
                "የ200 እና የ100 ብር ኖቶችን ሲያዘነብሉ መስኮት ያለው ክር ከወርቅ/ቢጫ ወደ አረንጓዴ ይቀየራል።",
                "በጀርባው ላይ ያለው የሚያንጸባርቅ መስመር በተለያየ አቅጣጫ ሲታይ ብርሃን ያንጸባርቃል።",
                "አግድምና ቀጥታ የታተሙት ተከታታይ ቁጥሮች አንድ ዓይነትና ጥርት ያሉ መሆናቸውን ያረጋግጡ።"
            )
        )
    )

    val denominationBriefs = listOf(
        DenominationBrief(
            denom = 200,
            colorNameEn = "Ochre / Warm Gold",
            colorNameAm = "ቢጫ / ወርቃማ",
            frontMotifEn = "White Pigeon (Peace) & Olive Branch",
            frontMotifAm = "ነጭ ርግብ (ሰላም) እና የወይራ ቅርንጫፍ",
            tactileMarkEn = "6 raised edge bars (3 pairs) for tactile ID",
            tactileMarkAm = "6 ከፍ ያሉ የዳሰሳ መስመሮች በጠርዙ ላይ"
        ),
        DenominationBrief(
            denom = 100,
            colorNameEn = "Blue / Sky Teal",
            colorNameAm = "ሰማያዊ",
            frontMotifEn = "Enat / Historic Castle Gate & Blue Nile",
            frontMotifAm = "ታሪካዊ ግንብ እና የአባይ ፏፏቴ",
            tactileMarkEn = "4 raised edge bars (2 pairs) for tactile ID",
            tactileMarkAm = "4 ከፍ ያሉ የዳሰሳ መስመሮች በጠርዙ ላይ"
        ),
        DenominationBrief(
            denom = 50,
            colorNameEn = "Red-Orange",
            colorNameAm = "ቀይ-ብርቱካናማ",
            frontMotifEn = "Agricultural Tractor & Industrial Progress",
            frontMotifAm = "የግብርና ትራክተር እና የኢንዱስትሪ እድገት",
            tactileMarkEn = "2 raised edge bars for tactile ID",
            tactileMarkAm = "2 ከፍ ያሉ የዳሰሳ መስመሮች በጠርዙ ላይ"
        ),
        DenominationBrief(
            denom = 10,
            colorNameEn = "Emerald Green",
            colorNameAm = "አረንጓዴ",
            frontMotifEn = "Camel Caravan & Coffee Harvest",
            frontMotifAm = "የግመል ቅፍለት እና የቡና ምርት",
            tactileMarkEn = "Single distinct raised edge mark",
            tactileMarkAm = "1 ከፍ ያለ የዳሰሳ ምልክት በጠርዙ ላይ"
        )
    )

    val handlingHabits = listOf(
        HandlingHabitItem(
            id = "habit_daylight",
            titleEn = "Verify 100 & 200 ETB notes before completing cash handover",
            titleAm = "ገንዘብ ከመቀበልዎ በፊት የ100 እና የ200 ብር ኖቶችን ያረጋግጡ",
            detailEn = "Always check at least two independent features (Tilt + Feel) before giving change.",
            detailAm = "መልስ ከመስጠትዎ በፊት ቢያንስ ሁለት ምልክቶችን (ማዘንበልና መዳበስ) ያረጋግጡ።"
        ),
        HandlingHabitItem(
            id = "habit_taped",
            titleEn = "Inspect heavily taped, stained, or folded corners carefully",
            titleAm = "በፕላስተር የተጣበቁ ወይም የቆሸሹ ኖቶችን በጥንቃቄ ይመርምሩ",
            detailEn = "Counterfeiters often soil, crumple, or tape notes across the security thread to hide missing optical shifts.",
            detailAm = "አጭበርባሪዎች የደህንነት ክር አለመኖሩን ለመደበቅ ኖቶችን ያቆሽሻሉ ወይም በፕላስተር ይሸፍናሉ።"
        ),
        HandlingHabitItem(
            id = "habit_serial",
            titleEn = "Cross-check repeated serial numbers on bulk stacks",
            titleAm = "በብዛት በሚቀበሉት ገንዘብ ላይ ተመሳሳይ ተከታታይ ቁጥር አለመኖሩን ያረጋግጡ",
            detailEn = "Photocopied counterfeit batches frequently share identical serial numbers like BD1029384.",
            detailAm = "በፎቶኮፒ የተባዙ ሐሰተኛ ኖቶች ብዙ ጊዜ አንድ ዓይነት ተከታታይ ቁጥር ይኖራቸዋል።"
        ),
        HandlingHabitItem(
            id = "habit_old_series",
            titleEn = "Reject demonetized pre-2020 10, 50, and 100 ETB notes",
            titleAm = "ከ2013 ዓ.ም በፊት የነበሩና የተሰረዙ የ10፣ 50 እና 100 ብር ኖቶችን አይቀበሉ",
            detailEn = "Per National Bank of Ethiopia reform, withdrawn legacy notes are no longer legal tender.",
            detailAm = "በኢትዮጵያ ብሔራዊ ባንክ መመሪያ መሰረት የቀድሞዎቹ ኖቶች ሕጋዊ መገበያያ አይደሉም።"
        )
    )

    val policyDirectives = listOf(
        PolicyDirectiveItem(
            id = "pol_proc_1110",
            category = PolicyCategory.LAW,
            codeRef = "Proc. No. 1110/2019 & NBE Directive",
            titleEn = "Prohibition on Circulating Counterfeit Currency",
            titleAm = "ሐሰተኛ ገንዘብ ማሰራጨትን የሚከለክል ፌዴራላዊ አዋጅ",
            summaryEn = "Knowingly passing, spending, or returning a suspected counterfeit note back to a customer is illegal under Ethiopian Federal Law.",
            summaryAm = "ሐሰተኛ መሆኑን እያወቁ ገንዘብ መክፈል፣ ማሰራጨት ወይም ለከፋዩ መልሶ መስጠት በኢትዮጵያ ህግ በጥብቅ የተከለከለ ነው።",
            bulletsEn = listOf(
                "Never hand a detected fake note back to the payer to 'avoid a loss' — doing so constitutes unlawful circulation.",
                "Merchants and cashiers must isolate suspected notes immediately and notify bank or law enforcement authorities.",
                "Even if received innocently, attempting to spend a known counterfeit note exposes the holder to criminal liability."
            ),
            bulletsAm = listOf(
                "ኪሳራን ለማስቀረት በሚል ሐሰተኛ ኖትን ለሰጠዎት ሰው መልሰው አይስጡ ወይም ለሌላ ሰው አያስተላልፉ።",
                "ነጋዴዎችና ገንዘብ ተቀባዮች የተጠረጠረውን ኖት ለይተው ለባንክ ወይም ለፖሊስ ማሳወቅ አለባቸው።",
                "ባለማወቅ የተቀበሉት ቢሆንም እንኳ ሐሰተኛ መሆኑን ካወቁ በኋላ ለግብይት መጠቀም በህግ ያስጠይቃል።"
            ),
            severityLabelEn = "Mandatory Law",
            severityLabelAm = "አስገዳጅ ህግ"
        ),
        PolicyDirectiveItem(
            id = "pol_crim_356",
            category = PolicyCategory.LAW,
            codeRef = "Ethiopian Criminal Code Art. 356–360",
            titleEn = "Criminal Penalties for Forgery & Uttering",
            titleAm = "የገንዘብ ማጭበርበርና ማተም የወንጀል ቅጣት (አንቀጽ 356–360)",
            summaryEn = "Counterfeiting Ethiopian legal tender, importing forged notes, or knowingly uttering counterfeit bills carries severe felony imprisonment.",
            summaryAm = "የኢትዮጵያን ሕጋዊ ገንዘብ ማተም፣ ማስገባት ወይም እያወቁ ማሰራጨት ከባድ የእስራት ቅጣት ያስከትላል።",
            bulletsEn = listOf(
                "Art. 356–357: Making, altering, or importing counterfeit currency is punishable with rigorous imprisonment.",
                "Art. 359: Passing counterfeit money received as genuine after discovering its falsity remains a punishable offense.",
                "Prompt voluntary reporting to police or a commercial bank demonstrates good faith and protects innocent victims."
            ),
            bulletsAm = listOf(
                "አንቀጽ 356–357፡ ሐሰተኛ ገንዘብ ማተም፣ መቀየር ወይም ከውጭ ማስገባት በጽኑ እስራት ያስቀጣል።",
                "አንቀጽ 359፡ ትክክለኛ መስሎት የተቀበለውን ኖት ሐሰተኛ መሆኑን ካወቀ በኋላ መልሶ መጠቀም ያስቀጣል።",
                "ወዲያውኑ ለፖሊስ ወይም ለባንክ ሪፖርት ማድረግ ንጹህ ተጎጂ መሆንዎን ያረጋግጣል።"
            ),
            severityLabelEn = "Penal Code",
            severityLabelAm = "የወንጀል ህግ"
        ),
        PolicyDirectiveItem(
            id = "pol_custody",
            category = PolicyCategory.PROTOCOL,
            codeRef = "Evidence Chain-of-Custody Guideline",
            titleEn = "Preserving Suspect Notes for Investigation",
            titleAm = "የተጠረጠረ ኖትን ለምርመራ በጥንቃቄ የመያዝ መመሪያ",
            summaryEn = "Physical handling affects forensic fingerprint and ink analysis. Follow safe containment until handed to authorities.",
            summaryAm = "የተጠረጠረው ኖት ላይ ያለውን አሻራና ማስረጃ ላለማጥፋት በጥንቃቄ መያዝ ያስፈልጋል።",
            bulletsEn = listOf(
                "Place the suspect note inside a clean, dry paper envelope or plastic sleeve without folding.",
                "Do not write on, stamp, staple, or tear the suspect banknote.",
                "Record date, time, transaction amount, location, and serial number in ETB verify."
            ),
            bulletsAm = listOf(
                "የተጠረጠረውን ኖት ሳያጥፉ በንጹህና ደረቅ ፖስታ ወይም የፕላስቲክ ከረጢት ውስጥ ያስቀምጡት።",
                "በኖቱ ላይ አይጻፉ፣ ማህተም አይምቱ፣ አያያዙት (ስቴፕል) ወይም አይቅደዱት።",
                "ቀኑን፣ ሰዓቱን፣ ቦታውንና ተከታታይ ቁጥሩን በETB verify መተግበሪያ ውስጥ ይመዝግቡ።"
            ),
            severityLabelEn = "Forensic Rule",
            severityLabelAm = "የማስረጃ አያያዝ"
        ),
        PolicyDirectiveItem(
            id = "pol_merchant",
            category = PolicyCategory.MERCHANT,
            codeRef = "NBE Cash Handler & Merchant Standard",
            titleEn = "Retailer, Taxi & Cashier Verification Duty",
            titleAm = "የነጋዴዎች፣ የታክሲ ሹፌሮችና የገንዘብ ተቀባዮች ግዴታ",
            summaryEn = "Businesses and transport operators handling high cash volumes must maintain front-line verification habits and zero-recirculation rules.",
            summaryAm = "በየቀኑ ብዙ ጥሬ ገንዘብ የሚያንቀሳቅሱ ነጋዴዎችና አገልግሎት ሰጪዎች የማረጋገጫ ልምድና ህግን መከተል አለባቸው።",
            bulletsEn = listOf(
                "Train staff on the 3-step Feel-Look-Tilt method for 100 and 200 ETB notes.",
                "Use ETB verify AI scanning + manual watermark checks during evening or low-light shifts.",
                "If safe, retain suspect note with a written acknowledgment and contact Federal Police (991 / 8044) or nearest bank."
            ),
            bulletsAm = listOf(
                "ሰራተኞችን በ3ቱ ደረጃዎች (መዳበስ፣ መመልከት፣ ማዘንበል) የ100 እና 200 ብር ኖቶችን እንዲፈትሹ ያሰልጥኑ።",
                "በምሽት ወይም ደካማ ብርሃን ባለበት ቦታ የመተግበሪያውን ፍተሻና የባትሪ ብርሃን ይጠቀሙ።",
                "ደህንነትዎ አስጊ ካልሆነ ኖቱን በማቆየት ለፖሊስ (991 / 8044) ወይም ለቅርብ ባንክ ያሳውቁ።"
            ),
            severityLabelEn = "Merchant Policy",
            severityLabelAm = "የነጋዴ መመሪያ"
        ),
        PolicyDirectiveItem(
            id = "pol_faq_bank",
            category = PolicyCategory.FAQ,
            codeRef = "NBE Public Guidance FAQ",
            titleEn = "Can Banks Replace or Reimburse Counterfeit Notes?",
            titleAm = "ባንኮች ሐሰተኛ ኖትን በትክክለኛ ይቀይሩልኛል?",
            summaryEn = "Counterfeit notes carry zero legal value and cannot be exchanged for genuine currency at NBE or commercial banks.",
            summaryAm = "ሐሰተኛ የብር ኖቶች ምንም ሕጋዊ ዋጋ ስለሌላቸው በባንክ ሊቀየሩ ወይም ሊመነዘሩ አይችሉም።",
            bulletsEn = listOf(
                "Commercial banks and NBE are legally required to impound counterfeit bills and issue a confiscation/verification receipt.",
                "By reporting immediately with source details, you help police dismantle counterfeit rings and prevent further community losses.",
                "Note: Mutilated GENUINE notes (at least 50%+ intact with readable serials) CAN be exchanged at NBE/banks under NBE mutilated note policy."
            ),
            bulletsAm = listOf(
                "ባንኮች ሐሰተኛ ኖት ሲያገኙ የመያዝና የማረጋገጫ ደረሰኝ የመስጠት ህጋዊ ግዴታ አለባቸው።",
                "መረጃውን ለፖሊስ በማሳወቅ የአጭበርባሪዎችን መረብ ለማፍረስና ሌሎችን ለመታደግ ይረዳሉ።",
                "ማሳሰቢያ፡ የተቀደደ ወይም የተጎዳ ትክክለኛ ኖት (ከ50% በላይ ያለውና ቁጥሩ የሚነበብ) በባንክ ሊቀየር ይችላል።"
            ),
            severityLabelEn = "Public FAQ",
            severityLabelAm = "የህዝብ ጥያቄ"
        ),
        PolicyDirectiveItem(
            id = "pol_faq_privacy",
            category = PolicyCategory.FAQ,
            codeRef = "ETB verify Privacy & Safety Policy",
            titleEn = "Anonymous Reporting & Personal Safety First",
            titleAm = "ስም ሳይገለጽ ሪፖርት ማድረግና የግል ደህንነት ቅድሚያ",
            summaryEn = "Your physical safety comes first. You can submit counterfeit sightings anonymously in ETB verify without creating an account.",
            summaryAm = "ከሁሉም በፊት የራስዎ ደህንነት ይቀድማል። በETB verify መተግበሪያ ውስጥ ያለ መለያና ስምዎን ሳይገልጹ ሪፖርት ማድረግ ይችላሉ።",
            bulletsEn = listOf(
                "Never confront suspected organized counterfeiters alone if you feel threatened — step away safely and dial 991 / 8044.",
                "ETB verify supports anonymous incident reports and encrypted local audit logs without requiring login.",
                "AI scan results are screening guidance; always verify physical security marks or consult a bank teller when unsure."
            ),
            bulletsAm = listOf(
                "ስጋት ከተሰማዎት አጭበርባሪዎችን ብቻዎን አይጋፈጡ — ወደ አስተማማኝ ቦታ ሄደው በ991 / 8044 ይደውሉ።",
                "ETB verify መለያ ሳይፈጥሩና ስምዎን ሳይገልጹ ሪፖርት እንዲያደርጉ ያስችልዎታል።",
                "የAI ውጤቱ አጋዥ መመሪያ ነው፤ ጥርጣሬ ካለ በእጅ ይመርምሩ ወይም ባንክ ይጠይቁ።"
            ),
            severityLabelEn = "Safety Policy",
            severityLabelAm = "የደህንነት መመሪያ"
        )
    )

    val encounterProtocolSteps = listOf(
        EncounterProtocolStep(
            step = 1,
            titleEn = "Stay Calm & Do Not Re-Circulate",
            titleAm = "ተረጋግተው ኖቱን አያሰራጩ",
            descEn = "Do not pass the suspected bill to another person or return it if you can safely retain it.",
            descAm = "የተጠረጠረውን ኖት ለሌላ ሰው አያስተላልፉ ወይም ደህንነትዎ ካልተነካ መልሰው አይስጡ።"
        ),
        EncounterProtocolStep(
            step = 2,
            titleEn = "Prioritize Your Physical Safety",
            titleAm = "ለግል ደህንነትዎ ቅድሚያ ይስጡ",
            descEn = "If the payer becomes hostile, do not argue or detain anyone physically. Note appearance/direction safely.",
            descAm = "ከፋዩ ጠብ ከፈጠረ አይጋፈጡ። በአስተማማኝ ሁኔታ የሰውየውንና የቦታውን ሁኔታ ብቻ ያስታውሱ።"
        ),
        EncounterProtocolStep(
            step = 3,
            titleEn = "Isolate Note in Dry Paper/Sleeve",
            titleAm = "ኖቱን በደረቅ ፖስታ ውስጥ ያስቀምጡ",
            descEn = "Handle by the edges and store flat to preserve fingerprints and evidence.",
            descAm = "የጣት አሻራና ማስረጃ እንዳይጠፋ ጠርዙን ብቻ በመያዝ በንጹህ ፖስታ ውስጥ ያስቀምጡት።"
        ),
        EncounterProtocolStep(
            step = 4,
            titleEn = "Scan Serial & Export PDF in ETB verify",
            titleAm = "ተከታታይ ቁጥሩን ስካን አድርገው ይመዝግቡ",
            descEn = "Capture serial number, denomination, and GPS zone to flag duplicate syndicate series.",
            descAm = "ተከታታይ ቁጥሩንና ቦታውን በመመዝገብ ተመሳሳይ ሐሰተኛ ኖቶችን ለመከታተል ያግዙ።"
        ),
        EncounterProtocolStep(
            step = 5,
            titleEn = "Report to Police (991 / 8044) or Bank",
            titleAm = "ለፖሊስ (991 / 8044) ወይም ለባንክ ያሳውቁ",
            descEn = "Hand over the suspect note to the Ethiopian Federal Police or nearest Commercial/NBE branch for official verification.",
            descAm = "ኖቱን ለፌዴራል ፖሊስ ወይም ለቅርብ የንግድ/ብሔራዊ ባንክ ቅርንጫፍ ያስረክቡ።"
        )
    )

    val quizQuestions = listOf(
        AwarenessQuizQuestion(
            id = 1,
            questionEn = "You inspect a 200 ETB note and discover it is likely counterfeit. Can you hand it back to the customer and ask for a different bill?",
            questionAm = "የ200 ብር ኖትን ፈትሸው ሐሰተኛ መሆኑን ካወቁ፣ ለደንበኛው መልሰው ሰጥተው ሌላ ብር መጠየቅ ይችላሉ?",
            optionsEn = listOf(
                "Yes, to avoid losing money",
                "No — returning or circulating known counterfeit currency violates Ethiopian law",
                "Yes, if you tear a corner off first"
            ),
            optionsAm = listOf(
                "አዎ፣ ኪሳራን ለማስቀረት ይቻላል",
                "አይቻልም — የታወቀ ሐሰተኛ ገንዘብ መልሶ መስጠት ወይም ማሰራጨት በህግ የተከለከለ ነው",
                "አዎ፣ ጫፉን ከቀደዱት በኋላ ይቻላል"
            ),
            correctIndex = 1,
            explanationEn = "Under Proclamation No. 1110/2019 and Criminal Code Art. 359, knowingly passing or returning a counterfeit note to circulation is unlawful.",
            explanationAm = "በአዋጅ ቁጥር 1110/2019 እና በወንጀል ህግ አንቀጽ 359 መሰረት ሐሰተኛ መሆኑን እያወቁ ገንዘብ መልሶ መስጠት ወይም ማሰራጨት በህግ ያስቀጣል።",
            referenceTag = "Proc. 1110/2019"
        ),
        AwarenessQuizQuestion(
            id = 2,
            questionEn = "When you tilt a genuine Series 2020 200 ETB or 100 ETB note, what happens to the windowed security thread?",
            questionAm = "ትክክለኛ የ2013/2020 ተከታታይ 200 ወይም 100 ብር ኖትን ሲያዘነብሉ መስኮት ያለው የደህንነት ክር ምን ይሆናል?",
            optionsEn = listOf(
                "It stays flat matte black from every angle",
                "It shifts color sharply between gold/yellow and green",
                "It disappears completely"
            ),
            optionsAm = listOf(
                "ከየትኛውም አቅጣጫ ጥቁር ሆኖ ይቆያል",
                "ከወርቅ/ቢጫ ወደ አረንጓዴ ቀለሙን በግልጽ ይቀይራል",
                "ሙሉ በሙሉ ይጠፋል"
            ),
            correctIndex = 1,
            explanationEn = "Genuine Series 2020 Ethiopian 100 & 200 ETB banknotes use an optical color-shifting security thread that transitions between gold and green.",
            explanationAm = "ትክክለኛ የ100 እና 200 ብር ኖቶች ሲዘነበሉ ከወርቅ ወደ አረንጓዴ ቀለም የሚቀይር የደህንነት ክር አላቸው።",
            referenceTag = "NBE Tilt Check"
        ),
        AwarenessQuizQuestion(
            id = 3,
            questionEn = "How should you store a suspected counterfeit note before handing it to authorities?",
            questionAm = "የተጠረጠረ ሐሰተኛ ኖትን ለባለሥልጣናት ከማስረከብዎ በፊት እንዴት መያዝ አለብዎት?",
            optionsEn = listOf(
                "Write 'FAKE' across the note with a marker",
                "Staple it to a paper receipt",
                "Place it flat in a clean, dry envelope without folding or marking"
            ),
            optionsAm = listOf(
                "በማርከር 'ሐሰተኛ' ብለው በላይ ላይ ይጻፉበት",
                "ከደረሰኝ ጋር በስቴፕል ያያይዙት",
                "ሳያጥፉና ሳይጽፉበት በንጹህና ደረቅ ፖስታ ውስጥ ያስቀምጡት"
            ),
            correctIndex = 2,
            explanationEn = "Keeping the note clean, unfolded, and unmarked preserves fingerprints and ink evidence for Federal Police forensic analysis.",
            explanationAm = "ኖቱን ሳያጥፉና ሳይጽፉበት በንጹህ ፖስታ ውስጥ ማስቀመጥ የጣት አሻራና የማስረጃ ጥራትን ይጠብቃል።",
            referenceTag = "Chain of Custody"
        ),
        AwarenessQuizQuestion(
            id = 4,
            questionEn = "Which tactile feature helps visually impaired citizens identify a genuine 200 ETB note?",
            questionAm = "ማየት የተሳናቸው ዜጎች ትክክለኛ የ200 ብር ኖትን ለመለየት የሚረዳው የዳሰሳ ምልክት የቱ ነው?",
            optionsEn = listOf(
                "6 raised intaglio edge bars (3 pairs) along the short edges",
                "A smooth glossy plastic laminate",
                "A QR code printed on the back"
            ),
            optionsAm = listOf(
                "በኖቱ ጠርዝ ላይ ያሉ 6 ከፍ ያሉ የዳሰሳ መስመሮች",
                "ለስላሳና የሚያንጸባርቅ ፕላስቲክ",
                "በጀርባው ላይ የታተመ QR ኮድ"
            ),
            correctIndex = 0,
            explanationEn = "Series 2020 ETB denominations feature distinct raised edge bar counts (200 ETB = 6 bars, 100 ETB = 4 bars, 50 ETB = 2 bars).",
            explanationAm = "የ2013/2020 የብር ኖቶች በጠርዛቸው ላይ የተለያየ ብዛት ያላቸው ከፍ ያሉ የዳሰሳ መስመሮች አሏቸው (200 ብር = 6 መስመሮች)።",
            referenceTag = "Tactile Accessibility"
        ),
        AwarenessQuizQuestion(
            id = 5,
            questionEn = "If you receive a genuine banknote that is torn/mutilated (more than 50% intact with legible serial numbers), what is the NBE policy?",
            questionAm = "ትክክለኛ የሆነ ነገር ግን የተቀደደ ኖት (ከ50% በላይ ያለውና ተከታታይ ቁጥሩ የሚነበብ) ቢኖርዎት የብሔራዊ ባንክ መመሪያ ምን ይላል?",
            optionsEn = listOf(
                "It can be exchanged at banks/NBE, unlike counterfeit notes which have zero value",
                "Banks reject all torn notes equally with fake notes",
                "You must tape it with opaque duct tape and spend it"
            ),
            optionsAm = listOf(
                "ከሐሰተኛ ኖት በተለየ መልኩ በባንክ/ብሔራዊ ባንክ ሊቀየር ይችላል",
                "ባንኮች የተቀደደ ትክክለኛ ኖትን እንደ ሐሰተኛ ኖት አይቀበሉም",
                "በወፍራም ፕላስተር አጣብቀው መክፈል አለብዎት"
            ),
            correctIndex = 0,
            explanationEn = "Mutilated genuine currency with sufficient intact area and readable serials can be redeemed at banks, whereas counterfeit currency has no monetary value.",
            explanationAm = "የተጎዳ ትክክለኛ ገንዘብ በቂ አካሉ ከተገኘ በባንክ ይቀየራል፤ ሐሰተኛ ኖት ግን ምንም ዋጋ የለውም።",
            referenceTag = "NBE Bank Policy"
        ),
        AwarenessQuizQuestion(
            id = 6,
            questionEn = "Which Ethiopian emergency numbers can citizens dial to report active counterfeit circulation?",
            questionAm = "ዜጎች ሐሰተኛ ገንዘብ በስርጭት ላይ ሲያገኙ ለፌዴራል ፖሊስ ሪፖርት ለማድረግ የሚደውሉበት የአደጋ ጊዜ ቁጥር የቱ ነው?",
            optionsEn = listOf(
                "991 or 8044 (Ethiopian Federal Police)",
                "100 only",
                "No hotline exists for currency fraud"
            ),
            optionsAm = listOf(
                "991 ወይም 8044 (የኢትዮጵያ ፌዴራል ፖሊስ)",
                "100 ብቻ",
                "ለገንዘብ ማጭበርበር የስልክ መስመር የለም"
            ),
            correctIndex = 0,
            explanationEn = "Citizens and merchants can contact the Ethiopian Federal Police via 991 or 8044, or visit the nearest Commercial Bank or NBE branch.",
            explanationAm = "ዜጎችና ነጋዴዎች በ991 ወይም 8044 ለፌዴራል ፖሊስ መደወል ወይም በአቅራቢያው ወደሚገኝ ባንክ ማሳወቅ ይችላሉ።",
            referenceTag = "Emergency Hotline"
        )
    )
}
