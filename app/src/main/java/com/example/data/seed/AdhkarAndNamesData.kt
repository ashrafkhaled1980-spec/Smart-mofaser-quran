package com.example.data.seed

import com.example.data.model.AllahName
import com.example.data.model.DhikrCategory
import com.example.data.model.DhikrItem

object AdhkarAndNamesData {

    val tasbihPresets: List<Pair<String, String>> = listOf(
        "سبحان الله" to "SubhanAllah",
        "الحمد لله" to "Alhamdulillah",
        "الله أكبر" to "Allahu Akbar",
        "لا إله إلا الله" to "La ilaha illallah",
        "أستغفر الله العظيم" to "Astaghfirullah",
        "سبحان الله وبحمده، سبحان الله العظيم" to "SubhanAllahi wa bihamdihi",
        "لا حول ولا قوة إلا بالله" to "La hawla wa la quwwata illa billah",
        "اللهم صلّ على نبينا محمد" to "Allahumma salli ala Muhammad"
    )

    val adhkarList: List<DhikrItem> = listOf(
        DhikrItem(
            "m1", DhikrCategory.MORNING,
            "أَصْبَحْنَا وَأَصْبَحَ الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لاَ إِلَهَ إِلاَّ اللَّهُ وَحْدَهُ لاَ شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ.",
            "رواه مسلم - أذكار الصباح", "Sahih Muslim - Morning",
            "We have reached the morning and at this very time all sovereignty belongs to Allah...",
            1
        ),
        DhikrItem(
            "m2", DhikrCategory.MORNING,
            "اللَّهُمَّ أَنْتَ رَبِّي لَا إِلَهَ إِلَّا أَنْتَ، خَلَقْتَنِي وَأَنَا عَبْدُكَ، وَأَنَا عَلَى عَهْدِكَ وَوَعْدِكَ مَا اسْتَطَعْتُ، أَعُوذُ بِكَ مِنْ شَرِّ مَا صَنَعْتُ، أَبُوءُ لَكَ بِنِعْمَتِكَ عَلَيَّ، وَأَبُوءُ بِذَنْبِي فَاغْفِرْ لِي فَإِنَّهُ لَا يَغْفِرُ الذُّنُوبَ إِلَّا أَنْتَ.",
            "سيد الاستغفار - البخاري", "Sayyid al-Istighfar - Bukhari",
            "O Allah, You are my Lord, none has the right to be worshipped except You...",
            1
        ),
        DhikrItem(
            "m3", DhikrCategory.MORNING,
            "بِسْمِ اللَّهِ الَّذِي لَا يَضُرُّ مَعَ اسْمِهِ شَيْءٌ فِي الْأَرْضِ وَلَا فِي السَّمَاءِ وَهُوَ السَّمِيعُ الْعَلِيمُ.",
            "رواه أبو داود والترمذي", "Abu Dawud & Tirmidhi",
            "In the name of Allah with whose name nothing is harmed on earth nor in the heavens.",
            3
        ),
        DhikrItem(
            "m4", DhikrCategory.MORNING,
            "حَسْبِيَ اللَّهُ لَا إِلَهَ إِلَّا هُوَ عَلَيْهِ تَوَكَّلْتُ وَهُوَ رَبُّ الْعَرْشِ الْعَظِيمِ.",
            "رواه أبو داود", "Abu Dawud",
            "Allah is sufficient for me. There is no deity except Him. On Him I have relied.",
            7
        ),
        DhikrItem(
            "m5", DhikrCategory.MORNING,
            "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ.",
            "رواه مسلم (من قالها مائة مرة حطت خطاياه)", "Sahih Muslim",
            "Glory be to Allah and praise Him.",
            100
        ),
        DhikrItem(
            "e1", DhikrCategory.EVENING,
            "أَمْسَيْنَا وَأَمْسَى الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لاَ إِلَهَ إِلاَّ اللَّهُ وَحْدَهُ لاَ شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ.",
            "رواه مسلم - أذكار المساء", "Sahih Muslim - Evening",
            "We have reached the evening and at this very time all sovereignty belongs to Allah...",
            1
        ),
        DhikrItem(
            "e2", DhikrCategory.EVENING,
            "أَعُوذُ بِكَلِمَاتِ اللَّهِ التَّامَّاتِ مِنْ شَرِّ مَا خَلَقَ.",
            "رواه مسلم", "Sahih Muslim",
            "I seek refuge in the perfect words of Allah from the evil of what He has created.",
            3
        ),
        DhikrItem(
            "e3", DhikrCategory.EVENING,
            "رَضِيتُ بِاللَّهِ رَبًّا، وَبِالْإِسْلَامِ دِينًا، وَبِمُحَمَّدٍ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ نَبِيًّا.",
            "رواه أحمد وأبو داود", "Ahmad & Abu Dawud",
            "I am pleased with Allah as a Lord, Islam as a religion, and Muhammad as a Prophet.",
            3
        ),
        DhikrItem(
            "e4", DhikrCategory.EVENING,
            "اللَّهُمَّ بِكَ أَمْسَيْنَا، وَبِكَ أَصْبَحْنَا، وَبِكَ نَحْيَا، وَبِكَ نَمُوتُ وَإِلَيْكَ الْمَصِيرُ.",
            "رواه الترمذي", "Tirmidhi",
            "O Allah, by You we enter the evening and by You we enter the morning...",
            1
        ),
        DhikrItem(
            "p1", DhikrCategory.AFTER_PRAYER,
            "أَسْتَغْفِرُ اللَّهَ (ثلاثاً) اللَّهُمَّ أَنْتَ السَّلاَمُ، وَمِنْكَ السَّلاَمُ، تَبَارَكْتَ يَا ذَا الْجَلاَلِ وَالإِكْرَامِ.",
            "رواه مسلم - دبر كل صلاة", "Sahih Muslim - After Prayer",
            "I seek the forgiveness of Allah (3x). O Allah, You are Peace and from You comes peace...",
            1
        ),
        DhikrItem(
            "p2", DhikrCategory.AFTER_PRAYER,
            "سُبْحَانَ اللَّهِ.",
            "التسبيح بعد الصلاة", "Tasbih after prayer",
            "Glory be to Allah.",
            33
        ),
        DhikrItem(
            "p3", DhikrCategory.AFTER_PRAYER,
            "الْحَمْدُ لِلَّهِ.",
            "التحميد بعد الصلاة", "Tahmid after prayer",
            "All praise is due to Allah.",
            33
        ),
        DhikrItem(
            "p4", DhikrCategory.AFTER_PRAYER,
            "اللَّهُ أَكْبَرُ.",
            "التكبير بعد الصلاة", "Takbir after prayer",
            "Allah is the Greatest.",
            33
        ),
        DhikrItem(
            "p5", DhikrCategory.AFTER_PRAYER,
            "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ.",
            "تمام المائة بعد الصلاة", "Completing 100 after prayer",
            "None has the right to be worshipped except Allah alone without partner...",
            1
        ),
        DhikrItem(
            "s1", DhikrCategory.SLEEP,
            "بِاسْمِكَ اللَّهُمَّ أَمُوتُ وَأَحْيَا.",
            "رواه البخاري - عند النوم", "Bukhari - Before Sleep",
            "In Your name, O Allah, I die and I live.",
            1
        ),
        DhikrItem(
            "s2", DhikrCategory.SLEEP,
            "اللَّهُمَّ قِنِي عَذَابَكَ يَوْمَ تَبْعَثُ عِبَادَكَ.",
            "رواه أبو داود والترمذي", "Abu Dawud & Tirmidhi",
            "O Allah, protect me from Your punishment on the Day You resurrect Your servants.",
            3
        ),
        DhikrItem(
            "s3", DhikrCategory.SLEEP,
            "سُبْحَانَ اللَّهِ (33)، وَالْحَمْدُ لِلَّهِ (33)، وَاللَّهُ أَكْبَرُ (34).",
            "وصية النبي ﷺ لفاطمة رضي الله عنها", "Bukhari & Muslim",
            "SubhanAllah (33), Alhamdulillah (33), Allahu Akbar (34).",
            1
        ),
        DhikrItem(
            "q1", DhikrCategory.QURAN_DUA,
            "رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً وَفِي الْآخِرَةِ حَسَنَةً وَقِنَا عَذَابَ النَّارِ.",
            "سورة البقرة - آية 201", "Surah Al-Baqarah 2:201",
            "Our Lord, give us in this world that which is good and in the Hereafter that which is good and protect us from the punishment of the Fire.",
            1
        ),
        DhikrItem(
            "q2", DhikrCategory.QURAN_DUA,
            "رَبَّنَا لَا تُزِغْ قُلُوبَنَا بَعْدَ إِذْ هَدَيْتَنَا وَهَبْ لَنَا مِن لَّدُنكَ رَحْمَةً ۚ إِنَّكَ أَنتَ الْوَهَّابُ.",
            "سورة آل عمران - آية 8", "Surah Aal-E-Imran 3:8",
            "Our Lord, let not our hearts deviate after You have guided us and grant us from Yourself mercy.",
            1
        ),
        DhikrItem(
            "q3", DhikrCategory.QURAN_DUA,
            "رَبِّ اشْرَحْ لِي صَدْرِي وَيَسِّرْ لِي أَمْرِي.",
            "سورة طه - آية 25-26", "Surah Taha 20:25-26",
            "My Lord, expand for me my breast [with assurance] and ease for me my task.",
            1
        ),
        DhikrItem(
            "c1", DhikrCategory.COMPREHENSIVE_DUA,
            "اللَّهُمَّ إِنِّي أَسْأَلُكَ مِنَ الْخَيْرِ كُلِّهِ عَاجِلِهِ وَآجِلِهِ، مَا عَلِمْتُ مِنْهُ وَمَا لَمْ أَعْلَمْ، وَأَعُوذُ بِكَ مِنَ الشَّرِّ كُلِّهِ عَاجِلِهِ وَآجِلِهِ.",
            "رواه ابن ماجه وأحمد", "Ibn Majah & Ahmad",
            "O Allah, I ask You for all good, immediate and future, what I know and what I do not know...",
            1
        ),
        DhikrItem(
            "c2", DhikrCategory.COMPREHENSIVE_DUA,
            "اللَّهُمَّ أَصْلِحْ لِي دِينِي الَّذِي هُوَ عِصْمَةُ أَمْرِي، وَأَصْلِحْ لِي دُنْيَايَ الَّتِي فِيهَا مَعَاشِي، وَأَصْلِحْ لِي آخِرَتِي الَّتِي فِيهَا مَعَادِي.",
            "رواه مسلم", "Sahih Muslim",
            "O Allah, set right for me my religion which is the safeguard of my affairs...",
            1
        ),
        DhikrItem(
            "c3", DhikrCategory.COMPREHENSIVE_DUA,
            "يَا مُقَلِّبَ الْقُلُوبِ ثَبِّتْ قَلْبِي عَلَى دِينِكَ.",
            "رواه الترمذي", "Tirmidhi",
            "O Turner of hearts, keep my heart firm upon Your religion.",
            3
        )
    )

    val allahNames: List<AllahName> = listOf(
        AllahName(1, "الرَّحْمَنُ", "Ar-Rahman", "الواسع الرحمة بجميع الخلق", "The Exceedingly Compassionate"),
        AllahName(2, "الرَّحِيمُ", "Ar-Rahim", "الرحيم بالمؤمنين خاصة", "The Exceedingly Merciful"),
        AllahName(3, "الْمَلِكُ", "Al-Malik", "المالك لكل شيء المتصرف فيه", "The King and Owner of Dominion"),
        AllahName(4, "الْقُدُّوسُ", "Al-Quddus", "المنزه عن كل نقص وعيب", "The Absolutely Pure"),
        AllahName(5, "السَّلَامُ", "As-Salam", "السالم من النقص ومانح السلام", "The Source of Peace and Safety"),
        AllahName(6, "الْمُؤْمِنُ", "Al-Mu'min", "المصدق لرسله والمؤمّن لعباده", "The Giver of Faith and Security"),
        AllahName(7, "الْمُهَيْمِنُ", "Al-Muhaymin", "الرقيب الحافظ لكل شيء", "The Guardian and Witness"),
        AllahName(8, "الْعَزِيزُ", "Al-Aziz", "القوي الغالب الذي لا يُقهر", "The Almighty"),
        AllahName(9, "الْجَبَّارُ", "Al-Jabbar", "القاهر والعظيم الذي يجبر المنكسرين", "The Compeller, The Restorer"),
        AllahName(10, "الْمُتَكَبِّرُ", "Al-Mutakabbir", "المتفرد بالعظمة والكبرياء", "The Supreme, The Majestic"),
        AllahName(11, "الْخَالِقُ", "Al-Khaliq", "المبدع للكائنات من العدم", "The Creator"),
        AllahName(12, "الْبَارِئُ", "Al-Bari'", "الذي خلق الخلق بريئاً من التفاوت", "The Evolver, The Maker"),
        AllahName(13, "الْمُصَوِّرُ", "Al-Musawwir", "المعطي لكل مخلوق صورته", "The Fashioner"),
        AllahName(14, "الْغَفَّارُ", "Al-Ghaffar", "الكثير المغفرة لذنوب عباده", "The Constant Forgiver"),
        AllahName(15, "الْقَهَّارُ", "Al-Qahhar", "الغالب الذي خضع له كل شيء", "The All-Subduer"),
        AllahName(16, "الْوَهَّابُ", "Al-Wahhab", "الكثير العطاء بلا مقابل", "The Supreme Bestower"),
        AllahName(17, "الرَّزَّاقُ", "Ar-Razzaq", "المتكفل بأرزاق الخلائق كلها", "The Provider"),
        AllahName(18, "الْفَتَّاحُ", "Al-Fattah", "الحاكم الفاتح لأبواب الرحمة والرزق", "The Opener, The Judge"),
        AllahName(19, "الْعَلِيمُ", "Al-Alim", "المحيط علمه بكل شيء", "The All-Knowing"),
        AllahName(20, "الْقَابِضُ", "Al-Qabid", "القابض للأرزاق والأرواح بحكمة", "The Withholder"),
        AllahName(21, "الْبَاسِطُ", "Al-Basit", "الموسع للرزق والرحمة لمن يشاء", "The Extender"),
        AllahName(22, "الْخَافِضُ", "Al-Khafid", "الذي يخفض من يستحق الخفض بعدله", "The Reducer"),
        AllahName(23, "الرَّافِعُ", "Ar-Rafi'", "الرافع لأقدار أوليائه", "The Exalter"),
        AllahName(24, "الْمُعِزُّ", "Al-Mu'izz", "واهب العزة لمن يشاء بطاعته", "The Honourer"),
        AllahName(25, "الْمُذِلُّ", "Al-Mudhill", "الذي يذل من يشاء بعدله", "The Dishonourer"),
        AllahName(26, "السَّمِيعُ", "As-Sami'", "الذي يسمع كل الأصوات خفيها وجليها", "The All-Hearing"),
        AllahName(27, "الْبَصِيرُ", "Al-Basir", "الذي يرى كل شيء مهما دق", "The All-Seeing"),
        AllahName(28, "الْحَكَمُ", "Al-Hakam", "الحاكم العدل الذي لا راد لحكمه", "The Impartial Judge"),
        AllahName(29, "الْعَدْلُ", "Al-Adl", "المنزه عن الظلم في قضائه", "The Utterly Just"),
        AllahName(30, "اللَّطِيفُ", "Al-Latif", "الرفيق بعباده الخبير بدقائق الأمور", "The Subtle One, The Kind"),
        AllahName(31, "الْخَبِيرُ", "Al-Khabir", "العالم ببواطن الأشياء وحقائقها", "The All-Aware"),
        AllahName(32, "الْحَلِيمُ", "Al-Halim", "الذي لا يعاجل العصاة بالعقوبة", "The Most Forbearing"),
        AllahName(33, "الْعَظِيمُ", "Al-Azim", "البالغ غاية العظمة والجلال", "The Magnificent"),
        AllahName(34, "الْغَفُورُ", "Al-Ghafur", "الساتر للذنوب المتجاوز عنها", "The Great Forgiver"),
        AllahName(35, "الشَّكُورُ", "Ash-Shakur", "المثيب على العمل القليل بالثواب الجزيل", "The Most Appreciative"),
        AllahName(36, "الْعَلِيُّ", "Al-Aliyy", "الرفيع القدر فوق جميع خلقه", "The Most High"),
        AllahName(37, "الْكَبِيرُ", "Al-Kabir", "العظيم الذي يصغر دونه كل شيء", "The Most Great"),
        AllahName(38, "الْحَفِيظُ", "Al-Hafiz", "الحافظ للكون ولأعمال العباد", "The Preserver"),
        AllahName(39, "الْمُقِيتُ", "Al-Muqit", "المقتدر الموصل للأقوات والأرزاق", "The Sustainer"),
        AllahName(40, "الْحَسِيبُ", "Al-Hasib", "الكافي لعباده والمحاسب لهم", "The Reckoner"),
        AllahName(41, "الْجَلِيلُ", "Al-Jalil", "المتصف بصفات الجلال والكمال", "The Majestic"),
        AllahName(42, "الْكَرِيمُ", "Al-Karim", "الكثير الخير والجود والعطاء", "The Most Generous"),
        AllahName(43, "الرَّقِيبُ", "Ar-Raqib", "المطلع على كل شيء لا يغيب عنه شيء", "The Watchful"),
        AllahName(44, "الْمُجِيبُ", "Al-Mujib", "المجيب لدعوة الداعين إذا دعوه", "The Responsive One"),
        AllahName(45, "الْوَاسِعُ", "Al-Wasi'", "الذي وسعت رحمته وعلمه كل شيء", "The All-Encompassing"),
        AllahName(46, "الْحَكِيمُ", "Al-Hakim", "الذي يضع كل شيء في موضعه اللائق", "The All-Wise"),
        AllahName(47, "الْوَدُودُ", "Al-Wadud", "المحب لعباده الصالحين والمحبوب في قلوبهم", "The Most Loving"),
        AllahName(48, "الْمَجِيدُ", "Al-Majid", "العظيم المجد والشرف والكرم", "The Glorious"),
        AllahName(49, "الْبَاعِثُ", "Al-Ba'ith", "الباعث للخلق بعد الموت ليوم الحساب", "The Resurrector"),
        AllahName(50, "الشَّهِيدُ", "Ash-Shahid", "الحاضر المطلع على كل شيء", "The All-Observing Witness"),
        AllahName(51, "الْحَقُّ", "Al-Haqq", "الثابت وجوده وربوبيته يقيناً", "The Absolute Truth"),
        AllahName(52, "الْوَكِيلُ", "Al-Wakil", "الكفيل بأرزاق الخلق ومصالحهم", "The Trustee, The Disposer"),
        AllahName(53, "الْقَوِيُّ", "Al-Qawiyy", "صاحب القوة الكاملة التي لا تضعف", "The All-Strong"),
        AllahName(54, "الْمَتِينُ", "Al-Matin", "الشديد القوة الذي لا يلحقه تعب", "The Firm, The Steadfast"),
        AllahName(55, "الْوَلِيُّ", "Al-Waliyy", "الناصر والمحب والمتولي لأمور عباده", "The Protecting Associate"),
        AllahName(56, "الْحَمِيدُ", "Al-Hamid", "المستحق للحمد والثناء في كل حال", "The Praiseworthy"),
        AllahName(57, "الْمُحْصِي", "Al-Muhsi", "المحيط بعدد كل شيء ومقداره", "The All-Enumerating"),
        AllahName(58, "الْمُبْدِئُ", "Al-Mubdi'", "الذي بدأ الخلق وأنشأه أول مرة", "The Originator"),
        AllahName(59, "الْمُعِيدُ", "Al-Mu'id", "الذي يعيد الخلق بعد الفناء", "The Restorer"),
        AllahName(60, "الْمُحْيِي", "Al-Muhyi", "واهب الحياة ومحيي الموتى", "The Giver of Life"),
        AllahName(61, "الْمُمِيتُ", "Al-Mumit", "مقدر الموت على كل حي", "The Bringer of Death"),
        AllahName(62, "الْحَيُّ", "Al-Hayy", "الدائم الحياة أزلاً وأبداً", "The Ever-Living"),
        AllahName(63, "الْقَيُّومُ", "Al-Qayyum", "القائم بنفسه المقيم لكل ما سواه", "The Sustainer of All"),
        AllahName(64, "الْوَاجِدُ", "Al-Wajid", "الغني الذي لا يعوزه شيء", "The Perceiver, The Finder"),
        AllahName(65, "الْمَاجِدُ", "Al-Majid", "الكثير الإحسان والرفعة والشرف", "The Illustrious, The Noble"),
        AllahName(66, "الْوَاحِدُ", "Al-Wahid", "الفرد المتفرد في ذاته وصفاته", "The One"),
        AllahName(67, "الْأَحَدُ", "Al-Ahad", "المنفرد بالكمال الذي لا نظير له", "The Unique, The Only One"),
        AllahName(68, "الصَّمَدُ", "As-Samad", "المقصود في جميع الحوائج", "The Eternal Refuge"),
        AllahName(69, "الْقَادِرُ", "Al-Qadir", "القادر على كل شيء بلا عجز", "The Omnipotent"),
        AllahName(70, "الْمُقْتَدِرُ", "Al-Muqtadir", "العظيم القدرة المتصرف كما يشاء", "The All-Determiner"),
        AllahName(71, "الْمُقَدِّمُ", "Al-Muqaddim", "الذي يقدم من يشاء بفضله وحكمته", "The Expediter"),
        AllahName(72, "الْمُؤَخِّرُ", "Al-Mu'akhkhir", "الذي يؤخر من يشاء بحكمته وعدله", "The Delayer"),
        AllahName(73, "الْأَوَّلُ", "Al-Awwal", "الذي ليس قبله شيء", "The First"),
        AllahName(74, "الْآخِرُ", "Al-Akhir", "الذي ليس بعده شيء", "The Last"),
        AllahName(75, "الظَّاهِرُ", "Az-Zahir", "العالي فوق كل شيء الظاهر بدلائله", "The Manifest"),
        AllahName(76, "الْبَاطِنُ", "Al-Batin", "المحتجب عن الأبصار العالم بالخفايا", "The Hidden One"),
        AllahName(77, "الْوَالِي", "Al-Wali", "المالك للأمور المتولي لتدبيرها", "The Governor"),
        AllahName(78, "الْمُتَعَالِي", "Al-Muta'ali", "المنزه عن سمات النقص والحدوث", "The Self-Exalted"),
        AllahName(79, "الْبَرُّ", "Al-Barr", "العطوف على عباده كثير الإحسان", "The Source of Goodness"),
        AllahName(80, "التَّوَّابُ", "At-Tawwab", "الذي يوفق للتوبة ويقبلها", "The Ever-Acceptor of Repentance"),
        AllahName(81, "الْمُنْتَقِمُ", "Al-Muntaqim", "المعاقب للطغاة والمجرمين بعدله", "The Avenger"),
        AllahName(82, "الْعَفُوُّ", "Al-Afuww", "الذي يمحو الذنوب ويتجاوز عنها", "The Pardoner"),
        AllahName(83, "الرَّؤُوفُ", "Ar-Ra'uf", "الشديد الرحمة واللطف بعباده", "The Most Kind"),
        AllahName(84, "مَالِكُ الْمُلْكِ", "Malik-ul-Mulk", "المتصرف في ملكه كيف يشاء", "Master of the Kingdom"),
        AllahName(85, "ذُو الْجَلَالِ وَالْإِكْرَامِ", "Dhul-Jalali wal-Ikram", "صاحب العظمة والكبرياء والفضل", "Lord of Glory and Honour"),
        AllahName(86, "الْمُقْسِطُ", "Al-Muqsit", "العادل في حكمه المنصف للمظلومين", "The Equitable"),
        AllahName(87, "الْجَامِعُ", "Al-Jami'", "الجامع للخلق ليوم لا ريب فيه", "The Gatherer"),
        AllahName(88, "الْغَنِيُّ", "Al-Ghaniyy", "المستغني عن كل ما سواه", "The Self-Sufficient"),
        AllahName(89, "الْمُغْنِي", "Al-Mughni", "المغني لمن يشاء من خلقه بفضله", "The Enricher"),
        AllahName(90, "الْمَانِعُ", "Al-Mani'", "الذي يمنع البلاء أو العطاء لحكمة", "The Withholder / Protector"),
        AllahName(91, "الضَّارُّ", "Ad-Darr", "المقدر للضر والابتلاء بحكمته", "The Distresser"),
        AllahName(92, "النَّافِعُ", "An-Nafi'", "المقدر للنفع والخير لمن يشاء", "The Propitious, The Benefactor"),
        AllahName(93, "النُّورُ", "An-Nur", "نور السماوات والأرض وهادي القلوب", "The Light"),
        AllahName(94, "الْهَادِي", "Al-Hadi", "الذي يهدي القلوب إلى الحق والإيمان", "The Guide"),
        AllahName(95, "الْبَدِيعُ", "Al-Badi'", "المبدع للخلق على غير مثال سابق", "The Incomparable Originator"),
        AllahName(96, "الْبَاقِي", "Al-Baqi", "الدائم البقاء الذي لا يفنى أبداً", "The Ever-Surviving"),
        AllahName(97, "الْوَارِثُ", "Al-Warith", "الباقي بعد فناء جميع الخلق", "The Inheritor"),
        AllahName(98, "الرَّشِيدُ", "Ar-Rashid", "المرشد إلى الصواب في أفعاله وأحكامه", "The Guide to the Right Path"),
        AllahName(99, "الصَّبُورُ", "As-Sabur", "الحليم الذي لا يعجل بالعقوبة", "The Patient")
    )
}
