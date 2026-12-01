package com.example.data.seed

import com.example.data.local.AyahEntity
import com.example.util.ArabicNormalizer

object QuranStarterData {
    private fun ayah(
        surah: Int,
        ayah: Int,
        page: Int,
        juz: Int,
        uthmani: String,
        muyassar: String,
        tantawi: String,
        textEn: String,
        tafsirMuyassarEn: String,
        tafsirTantawiEn: String
    ): AyahEntity = AyahEntity(
        surahNumber = surah,
        ayahNumber = ayah,
        pageNumber = page,
        juzNumber = juz,
        textUthmani = uthmani,
        textSimple = ArabicNormalizer.stripDiacritics(uthmani),
        tafsirMuyassar = muyassar,
        tafsirTantawi = tantawi,
        textEn = textEn,
        tafsirMuyassarEn = tafsirMuyassarEn,
        tafsirTantawiEn = tafsirTantawiEn
    )

    val starterAyahs: List<AyahEntity> = listOf(
        // Surah 1: Al-Fatihah (Page 1)
        ayah(
            1, 1, 1, 1,
            "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
            "أبتدئ قراءة القرآن باسم الله مستعيناً به، فـ(الله) علم على الرب المعبود بحق، و(الرحمن) ذو الرحمة العامة لجميع الخلق، و(الرحيم) ذو الرحمة الخاصة بالمؤمنين.",
            "أفتتح تلاوتي متبركاً ومستعيناً باسم الله تعالى، الجامع لصفات الجلال والكمال، الرحمن الذي وسعت رحمته كل شيء، الرحيم بعباده المؤمنين في الدنيا والآخرة.",
            "In the name of Allah, the Entirely Merciful, the Especially Merciful.",
            "I begin reciting the Quran in the name of Allah, seeking His help. Allah is the proper name of the one true Lord worthy of worship; Ar-Rahman signifies His all-encompassing mercy toward all creation, and Ar-Rahim signifies His special mercy bestowed upon the believers.",
            "I commence my recitation seeking blessing and aid through the name of Allah Almighty, who combines all attributes of majesty and perfection, the Most Merciful whose mercy encompasses everything, and the Especially Merciful to His faithful servants in this world and the Hereafter."
        ),
        ayah(
            1, 2, 1, 1,
            "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ",
            "الثناء الكامل على الله بصفاته التي كلها أوصاف كمال وبنعمه الظاهرة والباطنة، وهو سبحانه المربي جميع الخلق بنعمه والمالك لأمرهم.",
            "جميع المحامد وألوان الثناء خالصة لله وحده لا شريك له، فهو خالق المخلوقات كلها ومدبر شؤونها ومربيها بفضله وجوده.",
            "[All] praise is [due] to Allah, Lord of the worlds -",
            "Complete praise and gratitude belong to Allah for His attributes of absolute perfection and His apparent and hidden blessings. He alone nurtures, sustains, and governs all created worlds.",
            "Every form of praise and glorification belongs exclusively to Allah without partner, for He is the Creator of all beings, the Sovereign disposer of their affairs, and their Sustainer through His grace and generosity."
        ),
        ayah(
            1, 3, 1, 1,
            "ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
            "الرحمن الذي عمّت رحمته جميع الخلائق، الرحيم بالمؤمنين؛ وفي تكرارهما تأكيد على أن ربوبيته قائمة على الرحمة واللطف.",
            "وصف الله تعالى نفسه بالرحمة الواسعة الشاملة بعد وصفه بربوبية العالمين، ليربط قلوب العباد بالرجاء والمحبة والطاعة عن رغبة.",
            "The Entirely Merciful, the Especially Merciful,",
            "Ar-Rahman whose mercy extends to every creature, and Ar-Rahim toward the believers. Repeating these two names affirms that His Lordship over creation is founded upon mercy and gentleness.",
            "After declaring Himself Lord of all worlds, Allah describes Himself with vast, all-embracing mercy to fill the hearts of His servants with hope, love, and willing obedience."
        ),
        ayah(
            1, 4, 1, 1,
            "مَٰلِكِ يَوْمِ ٱلدِّينِ",
            "المتفرد بالملك والحكم يوم القيامة، يوم الجزاء والحساب، حيث لا يملك أحد لأحد شيئاً إلا بإذنه.",
            "المتصرف المطلق في يوم الحساب والجزاء، خصّه بالذكر لأن الملك فيه ظاهر لا ينازعه فيه أحد من المتجبرين في الدنيا.",
            "Sovereign of the Day of Recompense.",
            "He is the sole Sovereign and Judge on the Day of Resurrection, the Day of reckoning and recompense, when no soul has power over anything for another except by His permission.",
            "He is the absolute Ruler on the Day of Judgment and Recompense. That Day is singled out because His supreme sovereignty then becomes utterly manifest, unchallenged by any earthly tyrant."
        ),
        ayah(
            1, 5, 1, 1,
            "إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ",
            "نخصك وحدك بالعبادة والطاعة، ونخصك وحدك بطلب العون على عبادتك وفي كل أمورنا، ولا نرجو غيرك.",
            "إقرار صريح بتوحيد الألوهية والربوبية: لا نعبد أحداً سواك يا ربنا، ولا نطلب العون والتوفيق إلا منك وحدك، وتقديم المفعول يفيد الحصر.",
            "It is You we worship and You we ask for help.",
            "We dedicate our worship and obedience solely to You, and we seek assistance from You alone in worshipping You and in all our affairs, placing our hope in none other than You.",
            "This is a clear declaration of pure monotheism: we worship none beside You, O our Lord, and we seek help and success from You alone. Placing 'You' first emphasizes complete exclusivity."
        ),
        ayah(
            1, 6, 1, 1,
            "ٱهْدِنَا ٱلصِّرَٰطَ ٱلْمُسْتَقِيمَ",
            "دلّنا وأرشدنا وثبّتنا على الطريق الواضح الموصل إلى مرضاتك وجنتك، وهو الإسلام الذي لا اعوجاج فيه.",
            "وفقنا وزدنا هداية وثباتاً على المنهج القويم والطريق المعتدل الذي يبلغنا رضاك، والهداية هنا تشمل الإرشاد والتوفيق والثبات.",
            "Guide us to the straight path -",
            "Show us, direct us, and keep us steadfast upon the clear path that leads to Your pleasure and Paradise, which is the path of Islam free from any crookedness.",
            "Grant us guidance, clarity, and steadfastness upon the upright, balanced way leading to Your good pleasure. Here guidance encompasses knowledge, divine enabling, and perseverance."
        ),
        ayah(
            1, 7, 1, 1,
            "صِرَٰطَ ٱلَّذِينَ أَنْعَمْتَ عَلَيْهِمْ غَيْرِ ٱلْمَغْضُوبِ عَلَيْهِمْ وَلَا ٱلضَّآلِّينَ",
            "طريق الذين أنعمت عليهم بالهداية والاستقامة من النبيين والصديقين والشهداء والصالحين، غير طريق المغضوب عليهم الذين عرفوا الحق ولم يعملوا به، ولا طريق الضالين الذين تاهوا عن الحق لجهلهم.",
            "بيان للصراط المستقيم بأنه مسلك أهل النعمة والفضل، ومجانبة طريق من فسدت إرادتهم فعاندوا الحق، ومن فسد علمهم فضلّوا عن القصد.",
            "The path of those upon whom You have bestowed favor, not of those who have evoked [Your] anger or of those who are astray.",
            "The path of those whom You favored with guidance and uprightness—the prophets, the truthful, the martyrs, and the righteous—not the path of those who earned wrath by knowing the truth yet refusing to act upon it, nor of those who went astray through ignorance.",
            "This clarifies the straight path as the way of those blessed with divine grace, distinct from the way of those who knowingly rejected truth out of defiance and those who lost the right course out of error."
        ),

        // Surah 2: Al-Baqarah opening (Page 2) & Ayat Al-Kursi (Page 42)
        ayah(
            2, 1, 2, 1,
            "الٓمٓ",
            "هذه الحروف المقطعة في أوائل السور إشارة إلى إعجاز القرآن؛ فإنه مؤلف من مثل هذه الحروف التي يتكلم بها العرب ومع ذلك عجزوا عن الإتيان بمثله.",
            "حروف مقطعة استهل الله بها السورة لتنبيه الأسماع إلى أن هذا الكتاب المعجز مركب من الحروف التي تنطقون بها، مما يبرهن على مصدره الإلهي.",
            "Alif, Lam, Meem.",
            "These opening disjointed letters point to the miraculous nature of the Quran: it is composed of the very same Arabic letters people speak every day, yet humanity remains unable to produce anything like it.",
            "Opening letters placed by Allah at the start of the chapter to draw attention to the fact that this inimitable scripture uses the familiar letters of human speech, proving its divine origin."
        ),
        ayah(
            2, 2, 2, 1,
            "ذَٰلِكَ ٱلْكِتَٰبُ لَا رَيْبَ ۛ فِيهِ ۛ هُدًى لِّلْمُتَّقِينَ",
            "هذا القرآن العظيم لا شك فيه أنه منزل من عند الله، وهو نور وهداية للمتقين الذين يخافون الله ويؤدون فرائضه ويجتنبون نواهيه.",
            "الكتاب الكامل الشريف الذي لا يعتريه شك في صدقه وإعجازه، وقد جعل الله الانتفاع بهداية هذا الكتاب من نصيب أصحاب القلوب التقية الحية.",
            "This is the Book about which there is no doubt, a guidance for those conscious of Allah -",
            "This magnificent Quran contains no doubt whatsoever that it is revealed from Allah. It is light and guidance for the God-conscious who revere Allah, fulfill His obligations, and avoid His prohibitions.",
            "The sublime Book free from any doubt regarding its truth and miracle, whose spiritual guidance benefits those with living, reverent, God-conscious hearts."
        ),
        ayah(
            2, 3, 2, 1,
            "ٱلَّذِينَ يُؤْمِنُونَ بِٱلْغَيْبِ وَيُقِيمُونَ ٱلصَّلَوٰةَ وَمِمَّا رَزَقْنَٰهُمْ يُنفِقُونَ",
            "المتقون هم الذين يصدقون بالغيب الذي أخبر الله به مما لا تدركه الحواس، ويؤدون الصلاة تامة الأركان والخشوع، وينفقون مما آتاهم الله في وجوه الخير.",
            "وصف الله المتقين بصفات إيمانية وعملية متكاملة: تصديق بالحقائق الغيبية، وإقامة للصلاة بأركانها وروحها، وبذل من المال على وجه الشكر والتراحم.",
            "Who believe in the unseen, establish prayer, and spend out of what We have provided for them,",
            "The righteous are those who sincerely believe in the unseen realities Allah has informed them of beyond physical perception, establish prayer with proper devotion and pillars, and spend from what Allah provided them in charitable avenues.",
            "Allah describes the God-conscious through harmonious traits of faith and action: firm belief in the unseen, steadfast establishment of prayer in both form and spirit, and generous charity out of gratitude."
        ),
        ayah(
            2, 255, 42, 3,
            "ٱللَّهُ لَآ إِلَٰهَ إِلَّا هُوَ ٱلْحَىُّ ٱلْقَيُّومُ ۚ لَا تَأْخُذُهُۥ سِنَةٌ وَلَا نَوْمٌ ۚ لَّهُۥ مَا فِى ٱلسَّمَٰوَٰتِ وَمَا فِى ٱلْأَرْضِ ۗ مَن ذَا ٱلَّذِى يَشْفَعُ عِندَهُۥٓ إِلَّا بِإِذْنِهِۦ ۚ يَعْلَمُ مَا بَيْنَ أَيْدِيهِمْ وَمَا خَلْفَهُمْ ۖ وَلَا يُحِيطُونَ بِشَىْءٍ مِّنْ عِلْمِهِۦٓ إِلَّا بِمَا شَآءَ ۚ وَسِعَ كُرْسِيُّهُ ٱلسَّمَٰوَٰتِ وَٱلْأَرْضَ ۖ وَلَا يَـُٔودُهُۥ حِفْظُهُمَا ۚ وَهُوَ ٱلْعَلِىُّ ٱلْعَظِيمُ",
            "الله وحده المستحق للعبادة، الحي حياة كاملة أبدية، القيوم القائم على تدبير كل شيء. لا يصيبه نعاس ولا نوم، له ملك السماوات والأرض، لا يشفع أحد عنده إلا بإذنه، علمه محيط بالماضي والمستقبل، ولا يثقله حفظ السماوات والأرض وهو العلي العظيم.",
            "أعظم آية في كتاب الله، جمعت أصول التوحيد وأسماء الله الحسنى؛ فبدأت بتقريره الألوهية، ثم كمال الحياة والقيومية وتنزيهه عن النقص، ثم شمول الملك والعلم والسلطان وعظمة الكرسي وقدرته التي لا يعجزها حفظ الكون.",
            "Allah - there is no deity except Him, the Ever-Living, the Sustainer of [all] existence. Neither drowsiness overtakes Him nor sleep. To Him belongs whatever is in the heavens and whatever is on the earth. Who is it that can intercede with Him except by His permission? He knows what is [presently] before them and what will be after them, and they encompass not a thing of His knowledge except for what He wills. His Kursi extends over the heavens and the earth, and their preservation tires Him not. And He is the Most High, the Most Great.",
            "Allah alone deserves worship: the Ever-Living with eternal, perfect life, and the Self-Subsisting Sustainer who maintains all existence. Neither slumber nor sleep overtakes Him; to Him belongs everything in the heavens and earth. None can intercede without His permission, His knowledge encompasses all past and future, His Kursi spans the heavens and earth, preserving them never fatigues Him, and He is the Most High, the Supreme.",
            "The greatest verse of the Quran, uniting the foundations of monotheism and Allah's finest attributes: beginning with His sole divinity, His perfect life and governance free from any deficiency, followed by His absolute sovereignty, infinite knowledge, majestic Kursi, and effortless preservation of the universe."
        ),

        // Surah 103: Al-Asr (Page 601)
        ayah(
            103, 1, 601, 30,
            "وَٱلْعَصْرِ",
            "أقسم الله تعالى بالدهر والزمن لما فيه من العبر وتقلّب أحوال الخلق.",
            "أقسم الله سبحانه بالعصر، وهو الزمن الذي تجري فيه أعمال العباد ويكون ميداناً لربحهم أو خسارتهم.",
            "By time,",
            "Allah Almighty swears by time and passing eras because of the profound lessons and changing human conditions contained within it.",
            "Allah swears by time, the span in which human deeds unfold and serve as the arena for true success or ruin."
        ),
        ayah(
            103, 2, 601, 30,
            "إِنَّ ٱلْإِنسَٰنَ لَفِى خُسْرٍ",
            "إن جنس الإنسان في هلاك ونقصان وخسارة ما لم يتدارك عمره بالطاعة.",
            "جواب القسم يؤكد أن الإنسان معرض للخسران الحقيقي بانقضاء عمره فيما لا ينفعه عند ربه.",
            "Indeed, mankind is in loss,",
            "Mankind as a whole is in ruin, decline, and loss unless they redeem their fleeting lifespan through righteous obedience.",
            "The response to the oath affirms that humanity faces genuine spiritual loss as life passes away in pursuits that yield no benefit before Allah."
        ),
        ayah(
            103, 3, 601, 30,
            "إِلَّا ٱلَّذِينَ ءَامَنُوا۟ وَعَمِلُوا۟ ٱلصَّٰلِحَٰتِ وَتَوَاصَوْا۟ بِٱلْحَقِّ وَتَوَاصَوْا۟ بِٱلصَّبْرِ",
            "إلا الذين آمنوا بالله إيماناً صادقاً، وعملوا الأعمال الصالحة، وأوصى بعضهم بعضاً بالتمسك بالحق، وأوصى بعضهم بعضاً بالصبر على الطاعة وعن المعصية.",
            "استثناء يحدد أركان النجاة الأربعة: الإيمان الراسخ، والعمل الصالح المثمر، والتواصي بالحق دعوةً وتعاوناً، والتواصي بالصبر ثباتاً وتحملاً.",
            "Except for those who have believed and done righteous deeds and advised each other to truth and advised each other to patience.",
            "Except those who truly believe in Allah, perform righteous deeds, counsel one another to uphold truth, and encourage one another to remain patient in obedience and in avoiding sin.",
            "This exception sets forth the four pillars of salvation: deep-rooted faith, fruitful righteous action, mutual encouragement toward truth, and mutual counsel to steadfast patience."
        ),

        // Surah 112: Al-Ikhlas (Page 604)
        ayah(
            112, 1, 604, 30,
            "قُلْ هُوَ ٱللَّهُ أَحَدٌ",
            "قل يا محمد: الله هو الواحد الأحد المتفرد بالكمال والربوبية والألوهية، لا شريك له ولا مثيل.",
            "أمر للنبي صلى الله عليه وسلم ولأمته بإعلان عقيدة التوحيد الخالص: الله سبحانه متفرد بالوحدانية المطلقة ذاتاً وصفاتٍ وأفعالاً.",
            "Say, \"He is Allah, [who is] One,",
            "Say, O Muhammad: He is Allah, the One and Only, unique in perfection, Lordship, and divinity, having neither partner nor peer.",
            "A command to the Prophet and his community to proclaim pure monotheism: Allah is uniquely One in His essence, attributes, and actions."
        ),
        ayah(
            112, 2, 604, 30,
            "ٱللَّهُ ٱلصَّمَدُ",
            "الله المقصود وحده في قضاء الحوائج والرغائب على الدوام، الغني عن كل ما سواه، والمفتقر إليه جميع خلقه.",
            "السيد الكامل الذي يصمد إليه الخلائق في حاجاتهم وضروراتهم، وهو المنزه عن كل نقص وحاجة.",
            "Allah, the Eternal Refuge.",
            "Allah is the Eternal Refuge to whom all creatures continually turn for their needs, completely self-sufficient while every created thing depends upon Him.",
            "He is the Perfect Master to whom creation turns in every necessity, utterly free from any need or deficiency."
        ),
        ayah(
            112, 3, 604, 30,
            "لَمْ يَلِدْ وَلَمْ يُولَدْ",
            "ليس له ولد ولا والد ولا صاحبة، لأنه الغني الكامل الباقي أزلاً وأبداً.",
            "نفي قاطع للمماثلة والمجانسة والمادة؛ فلا يتفرع عنه شيء، ولا ينحدر عن أصل قبله.",
            "He neither begets nor is born,",
            "He has no child, parent, or consort, because He is completely self-sufficient, eternal without beginning or end.",
            "An absolute negation of physical descent or likeness: nothing originates from Him as offspring, nor did He emerge from any prior source."
        ),
        ayah(
            112, 4, 604, 30,
            "وَلَمْ يَكُن لَّهُۥ كُفُوًا أَحَدٌۢ",
            "ولم يكن له مثيل ولا نظير ولا مكافئ في أسمائه ولا صفاته ولا أفعاله.",
            "ختام حاسم يقرر تنزيه الله تعالى عن النظير والشبيه والمكافئ من أي وجه من الوجوه.",
            "Nor is there to Him any equivalent.\"",
            "There is nothing whatsoever comparable, equal, or similar to Him in His names, attributes, or deeds.",
            "A decisive conclusion affirming Allah's absolute transcendence above any peer, rival, or equal in any respect."
        ),

        // Surah 113: Al-Falaq (Page 604)
        ayah(
            113, 1, 604, 30,
            "قُلْ أَعُوذُ بِرَبِّ ٱلْفَلَقِ",
            "قل: أعتصم وألتجئ برب الصبح الذي يفلق الظلام بنوره ويفلق الحب والنوى بقدرته.",
            "توجيه للمؤمن بأن يلجأ ويحتمي برب الفلق، فالق الإصباح ومبدد الظلمات، من كل مخوف.",
            "Say, \"I seek refuge in the Lord of daybreak",
            "Say: I seek protection and shelter with the Lord of daybreak, who splits the darkness with dawn's light and splits seeds and kernels by His power.",
            "Guidance for the believer to take refuge in the Lord of the dawn—who cleaves darkness with light—against every source of harm."
        ),
        ayah(
            113, 2, 604, 30,
            "مِن شَرِّ مَا خَلَقَ",
            "من شر جميع المخلوقات المؤذية من إنس وجن ودواب وغيرها.",
            "استعاذة عامة شاملة من شر كل ذي شر في الكون كله.",
            "From the evil of that which He created",
            "From the harm of all harmful creatures, whether among humans, jinn, beasts, or anything else.",
            "A comprehensive plea for refuge from the evil of every source of harm across all of creation."
        ),
        ayah(
            113, 3, 604, 30,
            "وَمِن شَرِّ غَاسِقٍ إِذَا وَقَبَ",
            "ومن شر الليل الشديد الظلمة إذا دخل وأظلم، وما ينتشر فيه من الشرور.",
            "تخصيص للشرور التي تنشط في ظلمة الليل عند اشتداده، لطلب الحماية الربانية الدائمة.",
            "And from the evil of darkness when it settles",
            "And from the evil of deep night when it settles and grows dark, along with whatever harms spread during it.",
            "A specific supplication for divine protection against dangers and evils that intensify when the darkness of night descends."
        ),
        ayah(
            113, 4, 604, 30,
            "وَمِن شَرِّ ٱلنَّفَّٰثَٰتِ فِى ٱلْعُقَدِ",
            "ومن شر الساحرات اللاتي ينفثن في عقد الخيوط لإيذاء الناس.",
            "استعاذة من أذى السحر والسحرة ومكرهم الخفي بقدرة الله الحافظ.",
            "And from the evil of the blowers in knots",
            "And from the evil of practitioners of sorcery who blow upon tied knots seeking to harm people.",
            "Seeking protection through Allah's guarding power from the harm of witchcraft, sorcerers, and hidden plotting."
        ),
        ayah(
            113, 5, 604, 30,
            "وَمِن شَرِّ حَاسِدٍ إِذَا حَسَدَ",
            "ومن شر الحاسد الذي يكره نعمة الله على غيره ويتمنى زوالها ويسعى في الأذى.",
            "استعاذة من أذى الحسد حين يترجمه الحاسد إلى بغي وعدوان أو عين مؤذية.",
            "And from the evil of an envier when he envies.\"",
            "And from the evil of the envier who resents Allah's blessings upon others, wishes for their removal, and acts to cause harm.",
            "Seeking refuge from the harm of envy whenever an envious person acts upon it with malice, aggression, or the evil eye."
        ),

        // Surah 114: An-Nas (Page 604)
        ayah(
            114, 1, 604, 30,
            "قُلْ أَعُوذُ بِرَبِّ ٱلنَّاسِ",
            "قل: أتحصّن وألتجئ برب الناس جميعاً ومدبر شؤونهم ومربيهم.",
            "اعتصام بالله بصفته رب الناس الذي يرعاهم ويحفظهم ويدبر أمرهم.",
            "Say, \"I seek refuge in the Lord of mankind,",
            "Say: I fortify myself and seek shelter with the Lord of all mankind, who nurtures, sustains, and governs their affairs.",
            "Taking sanctuary with Allah as the Lord of all humanity, who cares for, protects, and directs their existence."
        ),
        ayah(
            114, 2, 604, 30,
            "مَلِكِ ٱلنَّاسِ",
            "ملك الناس المتصرف فيهم، الغني عنهم، الذي بيده أزمّة أمورهم.",
            "وصف الله بالملك التام للناس ليطمئن المستعيذ بأن لا سلطان فوق سلطانه.",
            "The Sovereign of mankind.",
            "The Sovereign King of mankind who holds complete authority over them, independent of them while holding the reins of all their affairs.",
            "Describing Allah as the absolute Sovereign of humanity reassures the seeker of refuge that no authority stands above His."
        ),
        ayah(
            114, 3, 604, 30,
            "إِلَٰهِ ٱلنَّاسِ",
            "معبودهم الحق الذي لا معبود بحق سواه.",
            "ترقٍّ في الصفات من الربوبية إلى الملك ثم إلى الألوهية التي تخلص لها القلوب.",
            "The God of mankind,",
            "Their true object of worship besides whom none has the right to be worshipped.",
            "An ascending progression of divine attributes from Lordship to Sovereignty to Divinity, to which hearts devote themselves sincerely."
        ),
        ayah(
            114, 4, 604, 30,
            "مِن شَرِّ ٱلْوَسْوَاسِ ٱلْخَنَّاسِ",
            "من شر الشيطان الذي يوسوس للإنسان عند غفلته ويخنس ويتوارى عند ذكر الله.",
            "تحذير من عدو خفي يلقي الشكوك والشهوات في النفس، لكنه ينهزم ويضعف بذكر الله.",
            "From the evil of the retreating whisperer -",
            "From the evil of Satan, who whispers temptations to a person in moments of heedlessness yet retreats and shrinks away when Allah is remembered.",
            "A warning against the unseen adversary who casts doubts and desires into the soul, yet weakens and flees upon the remembrance of Allah."
        ),
        ayah(
            114, 5, 604, 30,
            "ٱلَّذِى يُوَسْوِسُ فِى صُدُورِ ٱلنَّاسِ",
            "الذي يبث الشكوك والشرور والخواطر السيئة في قلوب الناس.",
            "بيان لموضع المعركة الخفية وهي الصدور ومنازع القلوب.",
            "Who whispers [evil] into the breasts of mankind -",
            "Who instills doubts, evil suggestions, and corrupt thoughts into the hearts and chests of people.",
            "Identifying the arena of this hidden spiritual struggle: the human breast and the inclinations of the heart."
        ),
        ayah(
            114, 6, 604, 30,
            "مِنَ ٱلْجِنَّةِ وَٱلنَّاسِ",
            "وهذه الوسوسة تكون من شياطين الجن ومن شياطين الإنس الذين يزينون الباطل.",
            "بيان أن دعاة السوء والوسوسة صنفان: من الجن الخفي، ومن الإنس الذين يغرّون الناس بالباطل.",
            "From among the jinn and mankind.\"",
            "This whispering comes from devils among both the unseen jinn and mischievous humans who beautify falsehood.",
            "Clarifying that whisperers of evil come in two forms: hidden devils of the jinn, and people who entice others toward falsehood."
        )
    )
}
