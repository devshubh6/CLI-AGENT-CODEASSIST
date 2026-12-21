package com.shubh.cliagents

/**
 * Screen texts of the Agents team, the Agents button and the Reset row, in every language of the plugin.
 *
 * One row = one English text with all its translations: Hindi, Hinglish, Arabic, Spanish, Portuguese (Brazil), Russian,
 * Chinese. Rows are looked up by [I18n.tr] after the older tables, so a text that is missing here only stays English.
 * Texts with {0} and {1} are filled in by [I18n.trf].
 */
internal object I18nExtra {
    private class Entry(val en: String, val v: List<String>)

    private fun r(en: String, hi: String, hl: String, ar: String, es: String, pt: String, ru: String, zh: String) =
        Entry(en, listOf(hi, hl, ar, es, pt, ru, zh))

    private val rows: List<Entry> = listOf(
        r("Agents", "एजेंट्स", "Agents", "الوكلاء", "Agentes", "Agentes", "Агенты", "智能体"),
        r("Agents team", "एजेंट टीम", "Agents team", "فريق الوكلاء", "Equipo de agentes", "Equipe de agentes", "Команда агентов", "智能体团队"),
        r("Architect is planning", "आर्किटेक्ट योजना बना रहा है", "Architect plan bana raha hai", "المهندس يخطط", "El arquitecto está planificando", "O arquiteto está planejando", "Архитектор планирует", "架构师正在规划"),
        r("Helpers are building", "सहायक एजेंट बना रहे हैं", "Helpers bana rahe hain", "المساعدون يبنون", "Los ayudantes están construyendo", "Os ajudantes estão construindo", "Помощники создают", "助手们正在构建"),
        r("Verifier checks and builds", "वेरिफ़ायर जाँच कर रहा है और बिल्ड कर रहा है", "Verifier check karke build kar raha hai", "المدقق يفحص ويبني", "El verificador revisa y compila", "O verificador confere e compila", "Проверяющий проверяет и собирает", "验证员正在检查并构建"),
        r("Writing the summary", "सारांश लिखा जा रहा है", "Summary likh raha hai", "يتم كتابة الملخص", "Escribiendo el resumen", "Escrevendo o resumo", "Пишется итог", "正在撰写总结"),
        r("Done", "पूरा हुआ", "Ho gaya", "تم", "Listo", "Pronto", "Готово", "完成"),
        r("Waiting", "इंतज़ार में", "Intezaar mein", "في الانتظار", "En espera", "Aguardando", "Ожидает", "等待中"),
        r("Queued", "कतार में", "Line mein", "في الطابور", "En cola", "Na fila", "В очереди", "排队中"),
        r("Starting", "शुरू हो रहा है", "Shuru ho raha hai", "جارٍ البدء", "Iniciando", "Iniciando", "Запуск", "启动中"),
        r("Goal", "लक्ष्य", "Goal", "الهدف", "Objetivo", "Objetivo", "Цель", "目标"),
        r("Plan", "योजना", "Plan", "تخطيط", "Plan", "Plano", "План", "规划"),
        r("Build", "बिल्ड", "Build", "بناء", "Construir", "Construir", "Сборка", "构建"),
        r("Verify", "जाँच", "Verify", "تحقق", "Verificar", "Verificar", "Проверка", "验证"),
        r("Fix", "सुधार", "Fix", "إصلاح", "Corregir", "Corrigir", "Исправление", "修复"),
        r("Summary", "सारांश", "Summary", "الملخص", "Resumen", "Resumo", "Итог", "总结"),
        r("Team log", "टीम लॉग", "Team log", "سجل الفريق", "Registro del equipo", "Registro da equipe", "Журнал команды", "团队日志"),
        r("Summary (also in the chat)", "सारांश (चैट में भी)", "Summary (chat mein bhi)", "الملخص (في المحادثة أيضًا)", "Resumen (también en el chat)", "Resumo (também no chat)", "Итог (также в чате)", "总结（聊天中也有）"),
        r("Build successful", "बिल्ड सफल रहा", "Build safal raha", "نجح البناء", "Compilación correcta", "Build bem-sucedido", "Сборка успешна", "构建成功"),
        r("Build failed", "बिल्ड फेल हुआ", "Build fail hua", "فشل البناء", "Falló la compilación", "O build falhou", "Сборка не удалась", "构建失败"),
        r(
            "Build result unknown (CodeAssist did not answer)",
            "बिल्ड का नतीजा पता नहीं (CodeAssist ने जवाब नहीं दिया)",
            "Build ka result pata nahi (CodeAssist ne jawab nahi diya)",
            "نتيجة البناء غير معروفة (لم يستجب CodeAssist)",
            "Resultado de la compilación desconocido (CodeAssist no respondió)",
            "Resultado do build desconhecido (o CodeAssist não respondeu)",
            "Результат сборки неизвестен (CodeAssist не ответил)",
            "构建结果未知（CodeAssist 没有响应）",
        ),
        r(
            "A build only proves it compiles. Run the app on your phone to see that it works.",
            "बिल्ड सिर्फ़ यह साबित करता है कि कोड कंपाइल होता है। ऐप को फ़ोन पर चलाकर देखें कि वह काम करता है।",
            "Build sirf ye batata hai ki code compile hota hai. App ko phone par chala ke dekho ki chalta hai ya nahi.",
            "البناء يثبت فقط أن الشيفرة تُترجم. شغّل التطبيق على هاتفك لترى أنه يعمل.",
            "Una compilación solo demuestra que el código compila. Ejecuta la app en tu teléfono para ver que funciona.",
            "Um build só prova que o código compila. Execute o app no celular para ver se funciona.",
            "Сборка лишь доказывает, что код компилируется. Запустите приложение на телефоне, чтобы проверить, что оно работает.",
            "构建成功只说明代码能编译。请在手机上运行应用，确认它能正常工作。",
        ),
        r("Stop all agents", "सभी एजेंट रोकें", "Saare agents roko", "إيقاف كل الوكلاء", "Detener todos los agentes", "Parar todos os agentes", "Остановить всех агентов", "停止所有智能体"),
        r("New task", "नया काम", "Naya kaam", "مهمة جديدة", "Nueva tarea", "Nova tarefa", "Новая задача", "新任务"),
        r("Start team", "टीम शुरू करें", "Team shuru karo", "ابدأ الفريق", "Iniciar equipo", "Iniciar equipe", "Запустить команду", "启动团队"),
        r("What should the team build?", "टीम क्या बनाए?", "Team kya banaye?", "ماذا يجب أن يبني الفريق؟", "¿Qué debe construir el equipo?", "O que a equipe deve construir?", "Что должна создать команда?", "团队应该构建什么？"),
        r("OpenCode is not installed (see Setup)", "OpenCode इंस्टॉल नहीं है (Setup देखें)", "OpenCode install nahi hai (Setup dekho)", "OpenCode غير مثبت (انظر الإعداد)", "OpenCode no está instalado (ver Setup)", "OpenCode não está instalado (veja Setup)", "OpenCode не установлен (см. Setup)", "未安装 OpenCode（见 Setup）"),
        r("Open a project first", "पहले कोई प्रोजेक्ट खोलें", "Pehle ek project kholo", "افتح مشروعًا أولاً", "Abre un proyecto primero", "Abra um projeto primeiro", "Сначала откройте проект", "请先打开一个项目"),
        r("Agents running at once", "एक साथ चलने वाले एजेंट", "Ek saath chalne wale agents", "الوكلاء العاملون في وقت واحد", "Agentes en paralelo", "Agentes em paralelo", "Агентов одновременно", "同时运行的智能体数"),
        // The team: names ...
        r("Architect", "आर्किटेक्ट", "Architect", "المهندس", "Arquitecto", "Arquiteto", "Архитектор", "架构师"),
        r("UI", "यूआई", "UI", "الواجهة", "Interfaz", "Interface", "Интерфейс", "界面"),
        r("Content & Design", "कंटेंट और डिज़ाइन", "Content & Design", "المحتوى والتصميم", "Contenido y diseño", "Conteúdo e design", "Контент и дизайн", "内容与设计"),
        r("Backend", "बैकएंड", "Backend", "الخلفية", "Backend", "Backend", "Бэкенд", "后端"),
        r("Data", "डेटा", "Data", "البيانات", "Datos", "Dados", "Данные", "数据"),
        r("Research & Assets", "रिसर्च और असेट", "Research & Assets", "البحث والأصول", "Investigación y recursos", "Pesquisa e recursos", "Исследование и ресурсы", "调研与素材"),
        r("Asset Maker", "असेट मेकर", "Asset Maker", "صانع الأصول", "Creador de recursos", "Criador de recursos", "Создатель ресурсов", "素材制作"),
        r("Integration", "इंटीग्रेशन", "Integration", "التكامل", "Integración", "Integração", "Интеграция", "集成"),
        r("Verifier", "वेरिफ़ायर", "Verifier", "المدقق", "Verificador", "Verificador", "Проверяющий", "验证员"),
        // ... and what each one does
        r("Plans the work, splits it, writes the summary", "काम की योजना बनाता है, बाँटता है, सारांश लिखता है", "Kaam ka plan banata hai, baantta hai, summary likhta hai", "يخطط العمل ويقسمه ويكتب الملخص", "Planifica el trabajo, lo reparte y escribe el resumen", "Planeja o trabalho, divide e escreve o resumo", "Планирует работу, распределяет её и пишет итог", "规划工作、分配任务并撰写总结"),
        r("Screens, layouts, theme, navigation", "स्क्रीन, लेआउट, थीम, नेविगेशन", "Screens, layouts, theme, navigation", "الشاشات والتخطيطات والمظهر والتنقل", "Pantallas, diseños, tema, navegación", "Telas, layouts, tema, navegação", "Экраны, макеты, тема, навигация", "界面、布局、主题、导航"),
        r("Story, levels, texts, balance, game/app design", "कहानी, लेवल, टेक्स्ट, बैलेंस, गेम/ऐप डिज़ाइन", "Story, levels, texts, balance, game/app design", "القصة والمراحل والنصوص والتوازن وتصميم اللعبة/التطبيق", "Historia, niveles, textos, equilibrio, diseño del juego/app", "História, fases, textos, balanceamento, design do jogo/app", "Сюжет, уровни, тексты, баланс, дизайн игры/приложения", "故事、关卡、文本、平衡、游戏/应用设计"),
        r("App logic, services, network", "ऐप लॉजिक, सर्विस, नेटवर्क", "App logic, services, network", "منطق التطبيق والخدمات والشبكة", "Lógica de la app, servicios, red", "Lógica do app, serviços, rede", "Логика приложения, сервисы, сеть", "应用逻辑、服务、网络"),
        r("Models, storage, repositories", "मॉडल, स्टोरेज, रिपॉज़िटरी", "Models, storage, repositories", "النماذج والتخزين والمستودعات", "Modelos, almacenamiento, repositorios", "Modelos, armazenamento, repositórios", "Модели, хранение, репозитории", "模型、存储、仓库"),
        r("Researches online, downloads assets", "ऑनलाइन खोज करता है, असेट डाउनलोड करता है", "Online research karta hai, assets download karta hai", "يبحث عبر الإنترنت وينزّل الأصول", "Investiga en línea y descarga recursos", "Pesquisa online e baixa recursos", "Ищет в интернете и скачивает ресурсы", "联网调研并下载素材"),
        r("Sprites, textures, icons, 3D models: download first, else generate", "स्प्राइट, टेक्सचर, आइकन, 3D मॉडल: पहले डाउनलोड, नहीं मिला तो खुद बनाना", "Sprites, textures, icons, 3D models: pehle download, nahi mila to khud banata hai", "الرسومات والخامات والأيقونات ونماذج 3D: التنزيل أولاً، وإلا التوليد", "Sprites, texturas, iconos, modelos 3D: primero descargar, si no, generar", "Sprites, texturas, ícones, modelos 3D: baixar primeiro, senão gerar", "Спрайты, текстуры, иконки, 3D-модели: сначала скачать, иначе создать", "精灵图、贴图、图标、3D 模型：先下载，找不到再生成"),
        r("Manifest, module.toml, dependencies, wiring", "मैनिफ़ेस्ट, module.toml, डिपेंडेंसी, जोड़ना", "Manifest, module.toml, dependencies, wiring", "الملف الوصفي وmodule.toml والاعتماديات والربط", "Manifest, module.toml, dependencias, conexión", "Manifest, module.toml, dependências, ligação", "Манифест, module.toml, зависимости, связывание", "清单文件、module.toml、依赖、整合连接"),
        r("Checks that it all fits, builds, sends errors back", "जाँचता है कि सब फ़िट होता है, बिल्ड करता है, गलतियाँ वापस भेजता है", "Check karta hai ki sab fit hota hai, build karta hai, errors wapas bhejta hai", "يتحقق من تناسق كل شيء، ويبني، ويعيد الأخطاء", "Comprueba que todo encaje, compila y devuelve los errores", "Verifica se tudo se encaixa, compila e devolve os erros", "Проверяет, что всё подходит, собирает и возвращает ошибки", "检查各部分是否匹配，构建，并把错误退回"),
        // Settings
        r("Reset OpenCode", "OpenCode रीसेट करें", "OpenCode reset karo", "إعادة ضبط OpenCode", "Restablecer OpenCode", "Redefinir OpenCode", "Сбросить OpenCode", "重置 OpenCode"),
        r("Tap again to reset OpenCode", "रीसेट के लिए फिर टैप करें", "Reset ke liye dobara tap karo", "اضغط مرة أخرى لإعادة الضبط", "Toca de nuevo para restablecer", "Toque de novo para redefinir", "Нажмите ещё раз для сброса", "再点一次以重置"),
        r("Stops the agents, deletes the CLI, downloads it again", "एजेंट रोकता है, CLI हटाता है, फिर से डाउनलोड करता है", "Agents rokta hai, CLI delete karta hai, phir se download karta hai", "يوقف الوكلاء ويحذف الأداة ثم ينزّلها من جديد", "Detiene los agentes, borra la CLI y la descarga de nuevo", "Para os agentes, apaga a CLI e baixa de novo", "Останавливает агентов, удаляет CLI и скачивает заново", "停止智能体，删除 CLI 并重新下载"),
        r("Deletes the OpenCode CLI and installs it again. Your chats are kept.", "OpenCode CLI हटाकर फिर से इंस्टॉल करता है। आपकी चैट सुरक्षित रहती हैं।", "OpenCode CLI delete karke phir se install karta hai. Tumhari chats bani rehti hain.", "يحذف أداة OpenCode ويثبتها من جديد. تبقى محادثاتك كما هي.", "Borra la CLI de OpenCode y la instala de nuevo. Tus chats se conservan.", "Apaga a CLI do OpenCode e instala de novo. Seus chats são mantidos.", "Удаляет CLI OpenCode и устанавливает заново. Ваши чаты сохраняются.", "删除 OpenCode CLI 并重新安装。你的聊天记录会保留。"),
        r("Install Sculta (3D models)", "Sculta इंस्टॉल करें (3D मॉडल)", "Sculta install karo (3D models)", "تثبيت Sculta (نماذج 3D)", "Instalar Sculta (modelos 3D)", "Instalar Sculta (modelos 3D)", "Установить Sculta (3D-модели)", "安装 Sculta（3D 模型）"),
        r(
            "Small 3D modeling engine for agents (GPL-3.0). The Asset Maker uses it to build 3D models (GLB).",
            "एजेंट के लिए छोटा 3D मॉडलिंग इंजन (GPL-3.0)। असेट मेकर इससे 3D मॉडल (GLB) बनाता है।",
            "Agents ke liye chhota 3D modeling engine (GPL-3.0). Asset Maker isse 3D models (GLB) banata hai.",
            "محرك نمذجة 3D صغير للوكلاء (GPL-3.0). يستخدمه صانع الأصول لبناء نماذج 3D (GLB).",
            "Pequeño motor de modelado 3D para agentes (GPL-3.0). El creador de recursos lo usa para crear modelos 3D (GLB).",
            "Pequeno motor de modelagem 3D para agentes (GPL-3.0). O criador de recursos o usa para criar modelos 3D (GLB).",
            "Небольшой движок 3D-моделирования для агентов (GPL-3.0). Создатель ресурсов использует его для 3D-моделей (GLB).",
            "面向智能体的小型 3D 建模引擎（GPL-3.0）。素材制作智能体用它构建 3D 模型（GLB）。",
        ),
        // With numbers in them ({0}, {1})
        r("Fixing errors (round {0})", "गलतियाँ सुधारी जा रही हैं (राउंड {0})", "Errors fix ho rahe hain (round {0})", "جارٍ إصلاح الأخطاء (الجولة {0})", "Corrigiendo errores (ronda {0})", "Corrigindo erros (rodada {0})", "Исправление ошибок (раунд {0})", "正在修复错误（第 {0} 轮）"),
        r("run {0}", "रन {0}", "run {0}", "تشغيل {0}", "ejecución {0}", "execução {0}", "запуск {0}", "第 {0} 次运行"),
        // Lines of the team log
        r("{0} helpers start working ({1} at a time).", "{0} सहायक काम शुरू करते हैं (एक बार में {1})।", "{0} helpers kaam shuru karte hain ({1} ek saath).", "يبدأ {0} مساعدين العمل ({1} في كل مرة).", "{0} ayudantes empiezan a trabajar ({1} a la vez).", "{0} ajudantes começam a trabalhar ({1} por vez).", "{0} помощников начинают работу (по {1} одновременно).", "{0} 个助手开始工作（每次 {1} 个）。"),
        r("Verifier builds again ...", "वेरिफ़ायर फिर से बिल्ड कर रहा है ...", "Verifier dobara build kar raha hai ...", "المدقق يبني مرة أخرى ...", "El verificador compila de nuevo ...", "O verificador compila de novo ...", "Проверяющий собирает снова ...", "验证员正在重新构建 ..."),
        r("Build result: {0}. Checklist complete: {1}.", "बिल्ड का नतीजा: {0}। चेकलिस्ट पूरी: {1}।", "Build result: {0}. Checklist poori: {1}.", "نتيجة البناء: {0}. القائمة مكتملة: {1}.", "Resultado de la compilación: {0}. Lista completa: {1}.", "Resultado do build: {0}. Lista completa: {1}.", "Результат сборки: {0}. Чек-лист выполнен: {1}.", "构建结果：{0}。清单完成：{1}。"),
        r("yes", "हाँ", "haan", "نعم", "sí", "sim", "да", "是"),
        r("no", "नहीं", "nahi", "لا", "no", "não", "нет", "否"),
        r("Errors go back to the helpers (round {0} of {1}) ...", "गलतियाँ सहायकों के पास वापस जा रही हैं (राउंड {0}/{1}) ...", "Errors wapas helpers ke paas ja rahe hain (round {0}/{1}) ...", "تعود الأخطاء إلى المساعدين (الجولة {0} من {1}) ...", "Los errores vuelven a los ayudantes (ronda {0} de {1}) ...", "Os erros voltam para os ajudantes (rodada {0} de {1}) ...", "Ошибки возвращаются помощникам (раунд {0} из {1}) ...", "错误退回给助手（第 {0}/{1} 轮）..."),
        r("Missing parts go back to the helpers (round {0} of {1}) ...", "छूटे हिस्से सहायकों के पास वापस जा रहे हैं (राउंड {0}/{1}) ...", "Chhoote parts wapas helpers ke paas ja rahe hain (round {0}/{1}) ...", "تعود الأجزاء الناقصة إلى المساعدين (الجولة {0} من {1}) ...", "Las partes que faltan vuelven a los ayudantes (ronda {0} de {1}) ...", "As partes que faltam voltam para os ajudantes (rodada {0} de {1}) ...", "Недостающие части возвращаются помощникам (раунд {0} из {1}) ...", "缺失的部分退回给助手（第 {0}/{1} 轮）..."),
        r("Stopped by you.", "आपने रोका।", "Tumne roka.", "أوقفتَه أنت.", "Detenido por ti.", "Parado por você.", "Остановлено вами.", "已被你停止。"),
        // Summary written by the app when the Architect could not write one
        r("Team's work", "टीम का काम", "Team ka kaam", "عمل الفريق", "Trabajo del equipo", "Trabalho da equipe", "Работа команды", "团队的工作"),
        r("(no report)", "(कोई रिपोर्ट नहीं)", "(koi report nahi)", "(لا يوجد تقرير)", "(sin informe)", "(sem relatório)", "(нет отчёта)", "（无报告）"),
        r("Build result", "बिल्ड का नतीजा", "Build result", "نتيجة البناء", "Resultado de la compilación", "Resultado do build", "Результат сборки", "构建结果"),
        r("Build successful. (Whether it works on the phone is another matter: run it yourself.)", "बिल्ड सफल रहा। (फ़ोन पर चलता है या नहीं, यह अलग बात है: खुद चलाकर देखें।)", "Build safal raha. (Phone par chalta hai ya nahi, wo alag baat hai: khud chala ke dekho.)", "نجح البناء. (أما عمله على الهاتف فأمر آخر: شغّله بنفسك.)", "Compilación correcta. (Que funcione en el teléfono es otra cuestión: pruébalo tú mismo.)", "Build bem-sucedido. (Se funciona no celular é outra questão: execute você mesmo.)", "Сборка успешна. (Работает ли она на телефоне — другой вопрос: запустите сами.)", "构建成功。（能否在手机上运行是另一回事：请自己运行试试。）"),
        r("Build failed, even after {0} rounds of fixing.", "{0} राउंड सुधार के बाद भी बिल्ड फेल हुआ।", "{0} round fix karne ke baad bhi build fail hua.", "فشل البناء حتى بعد {0} جولات إصلاح.", "La compilación falló incluso tras {0} rondas de corrección.", "O build falhou mesmo após {0} rodadas de correção.", "Сборка не удалась даже после {0} раундов исправлений.", "即使修复了 {0} 轮，构建仍然失败。"),
        r("No build happened or no result came. Build in CodeAssist yourself.", "बिल्ड नहीं हुआ या नतीजा नहीं मिला। CodeAssist में खुद बिल्ड करें।", "Build nahi hua ya result nahi mila. CodeAssist mein khud build karo.", "لم يتم البناء أو لم تصل نتيجة. ابنِ بنفسك في CodeAssist.", "No hubo compilación o no llegó resultado. Compila tú mismo en CodeAssist.", "Não houve build ou nenhum resultado chegou. Faça o build você mesmo no CodeAssist.", "Сборка не выполнялась или результат не пришёл. Соберите сами в CodeAssist.", "没有进行构建或没有收到结果。请在 CodeAssist 中自行构建。"),
        // The engine (v2): stages, new agents, new log lines
        r("Foundation is being built", "बुनियाद बनाई जा रही है", "Foundation ban raha hai", "يتم بناء الأساس", "Se está construyendo la base", "A base está sendo construída", "Создаётся основа", "正在搭建基础"),
        r("Features are being built", "फ़ीचर बनाए जा रहे हैं", "Features ban rahe hain", "يتم بناء الميزات", "Se están construyendo las funciones", "Os recursos estão sendo construídos", "Создаются функции", "正在构建功能"),
        r("Reviewing the code", "कोड की समीक्षा हो रही है", "Code review ho raha hai", "مراجعة الشيفرة", "Revisando el código", "Revisando o código", "Проверка кода", "正在审查代码"),
        r("Polishing the design", "डिज़ाइन निखारा जा रहा है", "Design polish ho raha hai", "تحسين التصميم", "Puliendo el diseño", "Polindo o design", "Доработка дизайна", "正在打磨设计"),
        r("The engine builds the app", "इंजन ऐप बिल्ड कर रहा है", "Engine app build kar raha hai", "المحرك يبني التطبيق", "El motor compila la app", "O motor compila o app", "Движок собирает приложение", "引擎正在构建应用"),
        r("Verifier checks the checklist", "वेरिफ़ायर चेकलिस्ट जाँच रहा है", "Verifier checklist check kar raha hai", "المدقق يفحص قائمة المراجعة", "El verificador revisa la lista", "O verificador confere a lista", "Проверяющий сверяет чек-лист", "验证员正在对照清单检查"),
        r("Foundation", "बुनियाद", "Foundation", "الأساس", "Base", "Base", "Основа", "基础"),
        r("Features", "फ़ीचर", "Features", "الميزات", "Funciones", "Recursos", "Функции", "功能"),
        r("Review", "समीक्षा", "Review", "مراجعة", "Revisión", "Revisão", "Ревью", "审查"),
        r("Final check", "अंतिम जाँच", "Final check", "الفحص النهائي", "Revisión final", "Verificação final", "Финальная проверка", "最终检查"),
        r("Code Reviewer", "कोड रिव्यूअर", "Code Reviewer", "مراجع الشيفرة", "Revisor de código", "Revisor de código", "Проверяющий код", "代码审查员"),
        r("UI Designer", "यूआई डिज़ाइनर", "UI Designer", "مصمم الواجهة", "Diseñador de interfaz", "Designer de interface", "UI-дизайнер", "界面设计师"),
        r("Hunts bugs, fixes what is broken, last-resort fixer", "बग ढूँढता है, जो टूटा है उसे ठीक करता है, आख़िरी सहारा", "Bugs dhoondta hai, jo toota hai theek karta hai, aakhri sahara", "يبحث عن الأخطاء ويصلح ما تعطل، آخر حل", "Caza errores y arregla lo roto, último recurso", "Caça bugs e conserta o que quebrou, último recurso", "Ищет баги и чинит сломанное, последняя инстанция", "找 bug、修复故障、最后的兜底"),
        r("Applies the design system, polishes every screen", "डिज़ाइन सिस्टम लागू करता है, हर स्क्रीन निखारता है", "Design system lagata hai, har screen polish karta hai", "يطبّق نظام التصميم ويحسّن كل شاشة", "Aplica el sistema de diseño y pule cada pantalla", "Aplica o sistema de design e poleia cada tela", "Применяет дизайн-систему и дорабатывает каждый экран", "应用设计系统，打磨每个界面"),
        r("Checks the finished project against the checklist", "तैयार प्रोजेक्ट को चेकलिस्ट से मिलाता है", "Taiyaar project ko checklist se milata hai", "يقارن المشروع النهائي بقائمة المراجعة", "Compara el proyecto terminado con la lista", "Compara o projeto pronto com a lista", "Сверяет готовый проект с чек-листом", "对照清单检查完成的项目"),
        r("Foundation: {0} agents start ({1} at a time).", "बुनियाद: {0} एजेंट शुरू करते हैं (एक बार में {1})।", "Foundation: {0} agents shuru karte hain ({1} ek saath).", "الأساس: يبدأ {0} وكلاء ({1} في كل مرة).", "Base: empiezan {0} agentes ({1} a la vez).", "Base: {0} agentes começam ({1} por vez).", "Основа: запускаются {0} агентов (по {1} одновременно).", "基础：{0} 个智能体开始工作（每次 {1} 个）。"),
        r("Features: {0} agents start ({1} at a time).", "फ़ीचर: {0} एजेंट शुरू करते हैं (एक बार में {1})।", "Features: {0} agents shuru karte hain ({1} ek saath).", "الميزات: يبدأ {0} وكلاء ({1} في كل مرة).", "Funciones: empiezan {0} agentes ({1} a la vez).", "Recursos: {0} agentes começam ({1} por vez).", "Функции: запускаются {0} агентов (по {1} одновременно).", "功能：{0} 个智能体开始工作（每次 {1} 个）。"),
        r("Engine builds the app ({0}) ...", "इंजन ऐप बिल्ड कर रहा है ({0}) ...", "Engine app build kar raha hai ({0}) ...", "المحرك يبني التطبيق ({0}) ...", "El motor compila la app ({0}) ...", "O motor compila o app ({0}) ...", "Движок собирает приложение ({0}) ...", "引擎正在构建应用（{0}）..."),
        r("Build ({0}): {1}", "बिल्ड ({0}): {1}", "Build ({0}): {1}", "البناء ({0}): {1}", "Compilación ({0}): {1}", "Build ({0}): {1}", "Сборка ({0}): {1}", "构建（{0}）：{1}"),
        r("Errors go to the agents that wrote those files (round {0} of {1}) ...", "गलतियाँ उन एजेंटों के पास जा रही हैं जिन्होंने वे फ़ाइलें लिखीं (राउंड {0}/{1}) ...", "Errors un agents ke paas ja rahe hain jinhone wo files likhi (round {0}/{1}) ...", "تذهب الأخطاء إلى الوكلاء الذين كتبوا تلك الملفات (الجولة {0} من {1}) ...", "Los errores van a los agentes que escribieron esos archivos (ronda {0} de {1}) ...", "Os erros vão para os agentes que escreveram esses arquivos (rodada {0} de {1}) ...", "Ошибки уходят агентам, которые написали эти файлы (раунд {0} из {1}) ...", "错误发给编写这些文件的智能体（第 {0}/{1} 轮）..."),
        r("The reviewer fixes the remaining errors (round {0} of {1}) ...", "रिव्यूअर बची हुई गलतियाँ ठीक कर रहा है (राउंड {0}/{1}) ...", "Reviewer bache hue errors theek kar raha hai (round {0}/{1}) ...", "المراجع يصلح الأخطاء المتبقية (الجولة {0} من {1}) ...", "El revisor corrige los errores restantes (ronda {0} de {1}) ...", "O revisor corrige os erros restantes (rodada {0} de {1}) ...", "Проверяющий исправляет оставшиеся ошибки (раунд {0} из {1}) ...", "审查员正在修复剩余错误（第 {0}/{1} 轮）..."),
        r("Missing parts go back to their owners (round {0} of {1}) ...", "छूटे हिस्से अपने मालिकों के पास वापस जा रहे हैं (राउंड {0}/{1}) ...", "Chhoote parts apne owners ke paas wapas ja rahe hain (round {0}/{1}) ...", "تعود الأجزاء الناقصة إلى أصحابها (الجولة {0} من {1}) ...", "Las partes que faltan vuelven a sus responsables (ronda {0} de {1}) ...", "As partes que faltam voltam aos responsáveis (rodada {0} de {1}) ...", "Недостающее возвращается ответственным (раунд {0} из {1}) ...", "缺失的部分退回给负责人（第 {0}/{1} 轮）..."),
        r("Checklist complete: {0}.", "चेकलिस्ट पूरी: {0}।", "Checklist poori: {0}.", "القائمة مكتملة: {0}.", "Lista completa: {0}.", "Lista completa: {0}.", "Чек-лист выполнен: {0}.", "清单完成：{0}。"),
    )

    private fun column(i: Int): Map<String, String> = rows.associate { it.en to it.v[i] }

    val hi: Map<String, String> = column(0)
    val hl: Map<String, String> = column(1)

    private val tables: Map<String, Map<String, String>> = mapOf(
        "ar" to column(2),
        "es" to column(3),
        "pt" to column(4),
        "ru" to column(5),
        "zh" to column(6),
    )

    /** The table of a built-in language (Arabic, Spanish, Portuguese, Russian, Chinese), or null. */
    fun table(code: String): Map<String, String>? = tables[code]

    /** All the English texts of this file: they are also sent to OpenCode when a language has no built-in table. */
    val keys: Set<String> get() = hi.keys
}
