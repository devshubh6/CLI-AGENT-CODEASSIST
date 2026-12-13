package com.shubh.cliagents

/** One entry of the language picker in the plugin's Settings. */
internal class LangOption(val code: String, val label: String)

/**
 * All the languages of the plugin, in one place: the ones CodeAssist offers (English, Arabic, Spanish, Portuguese (Brazil),
 * Russian, Simplified Chinese) plus Hinglish. Hindi and Hinglish live in [I18n].
 *
 * Every language is a list of values in the same order as [keys]. To add a language: add a list with as many values as
 * [keys], add it to [tables] and to [options], and add its [Dyn] templates to [dyns]. A list of the wrong size is ignored
 * (the screen stays in English), so a typo here can never crash the plugin.
 */
internal object Languages {
    /** The choices in the picker. "auto" follows CodeAssist; its label comes from [I18n]. */
    val options: List<LangOption> = listOf(
        LangOption("auto", ""),
        LangOption("en", "English"),
        LangOption("ar", "العربية"),
        LangOption("es", "Español"),
        LangOption("pt", "Português (Brasil)"),
        LangOption("ru", "Русский"),
        LangOption("zh", "简体中文"),
        LangOption("hinglish", "Hinglish"),
    )

    val codes: Set<String> = setOf("ar", "es", "pt", "ru", "zh")

    fun nativeName(code: String): String? = options.firstOrNull { it.code == code }?.label?.ifEmpty { null }

    /** The English texts of the screens. They are also the keys of every translation. */
    val keys: List<String> = listOf(
        "Ready", // 1
        "Working",
        "Working ...",
        "Starting OpenCode ...",
        "Opening session ...",
        "Stopped",
        "Failed", // 7
        "Settings",
        "Agent",
        "Ask before acting",
        "Asks before editing files or running commands.",
        "Restart agent",
        "Stop agent",
        "Chat",
        "Copy whole chat",
        "Tools",
        "Terminal log",
        "Setup",
        "Everything is installed",
        "OpenCode is not installed yet",
        "Project",
        "No project open",
        "Language",
        "Auto (follows CodeAssist)", // 24
        "Back to chat",
        "What should we work on?",
        "OpenCode is not installed",
        "Open Setup",
        "Message the agent",
        "Starting the agent ...",
        "Photo",
        "File",
        "Model",
        "Permission needed",
        "Allow",
        "Allow once",
        "Allow always",
        "Reject",
        "Deny", // 39
        "Choose a photo",
        "Choose a file",
        "Free only",
        "Show all",
        "FREE",
        "No free model found. Tap \"Show all\".",
        "Tokens",
        "All time",
        "30 days",
        "7 days",
        "Today",
        "Model in use",
        "OpenCode default",
        "OpenCode printed nothing. Chat with it first, then reload.", // 53
        "No photos found in DCIM, Pictures, Screenshots or Download. If you have photos there, give CodeAssist \"All files access\" (Android Settings, Apps, CodeAssist, Permissions).",
        "Cannot read this folder. CodeAssist may need \"All files access\" (Android Settings, Apps, CodeAssist, Permissions).",
        "Chat history",
        "No saved chats yet.\nA chat is saved as soon as you send a message in it.",
        "Open now", // 58
        "Install",
        "Download",
        "Reinstall",
        "A small Linux system (about 30 MB)",
        "Official binary download (fast, no apt)",
        "Open-source coding agent",
        "Old Gemini CLI install",
        "Gemini CLI is no longer part of this plugin. You can remove it to free space.",
        "Remove Gemini CLI",
        "Maintenance",
        "Use these if an install keeps failing. Re-download and Delete remove everything installed in Ubuntu.",
        "Repair",
        "Refresh",
        "Re-download",
        "Delete Ubuntu",
        "Tap again to confirm", // 74
        "Terminal",
        "Cancel",
        "Logs appear here when you download or install something.", // 77
    )

    /** Templates for texts with numbers in them. {0} and {1} are filled in. */
    private class Dyn(
        val working: String,
        val running: String,
        val saved: String,
        val messages: String,
        val exited: String,
        val now: String,
        val justNow: String,
        val minAgo: String,
        val hourAgo: String,
        val dayAgo: String,
        val contextWindow: String,
        val maxReply: String,
        val tokens: String,
        val modelFail: String,
    )

    private fun build(values: List<String>): Map<String, String> =
        if (values.size == keys.size) keys.zip(values).toMap() else emptyMap()

    private val ar = listOf(
        "جاهز", "قيد العمل", "قيد العمل ...", "جارٍ تشغيل OpenCode ...", "جارٍ فتح الجلسة ...", "متوقف", "فشل", // 1-7
        "الإعدادات", "الوكيل", "اسأل قبل التنفيذ", "يسأل قبل تعديل الملفات أو تشغيل الأوامر.", "إعادة تشغيل الوكيل", "إيقاف الوكيل", // 8-13
        "المحادثة", "نسخ المحادثة كاملة", "الأدوات", "سجل الطرفية", "الإعداد", "كل شيء مثبّت", "OpenCode غير مثبّت بعد", // 14-20
        "المشروع", "لا يوجد مشروع مفتوح", "اللغة", "تلقائي (يتبع CodeAssist)", // 21-24
        "العودة إلى المحادثة", "على ماذا نعمل اليوم؟", "OpenCode غير مثبّت", "فتح الإعداد", "اكتب رسالة للوكيل", "جارٍ تشغيل الوكيل ...", // 25-30
        "صورة", "ملف", "النموذج", "مطلوب إذن", "سماح", "السماح مرة واحدة", "السماح دائمًا", "رفض", "رفض", // 31-39
        "اختر صورة", "اختر ملفًا", "المجاني فقط", "عرض الكل", "مجاني", "لم يُعثر على نموذج مجاني. اضغط «عرض الكل».", // 40-45
        "الرموز", "كل الوقت", "30 يومًا", "7 أيام", "اليوم", "النموذج المستخدم", "الافتراضي في OpenCode", // 46-52
        "لم يُخرج OpenCode أي شيء. تحدّث معه أولًا ثم أعد التحميل.", // 53
        "لم يتم العثور على صور في DCIM أو Pictures أو Screenshots أو Download. إذا كانت صورك هناك، فامنح CodeAssist «الوصول إلى كل الملفات» (إعدادات Android، التطبيقات، CodeAssist، الأذونات).", // 54
        "تعذّرت قراءة هذا المجلد. قد يحتاج CodeAssist إلى «الوصول إلى كل الملفات» (إعدادات Android، التطبيقات، CodeAssist، الأذونات).", // 55
        "سجل المحادثات", // 56
        "لا توجد محادثات محفوظة بعد.\nتُحفظ المحادثة بمجرد إرسال رسالة فيها.", // 57
        "مفتوحة الآن", // 58
        "تثبيت", "تنزيل", "إعادة التثبيت", "نظام Linux صغير (حوالي 30 ميغابايت)", "تنزيل الملف التنفيذي الرسمي (سريع، بدون apt)", // 59-63
        "وكيل برمجة مفتوح المصدر", "تثبيت Gemini CLI القديم", // 64-65
        "لم يعد Gemini CLI جزءًا من هذه الإضافة. يمكنك حذفه لتحرير مساحة.", "حذف Gemini CLI", "الصيانة", // 66-68
        "استخدم هذه الخيارات إذا استمر فشل التثبيت. إعادة التنزيل والحذف تزيلان كل ما ثُبّت في Ubuntu.", // 69
        "إصلاح", "تحديث", "إعادة التنزيل", "حذف Ubuntu", "اضغط مرة أخرى للتأكيد", // 70-74
        "الطرفية", "إلغاء", "تظهر السجلات هنا عند تنزيل شيء أو تثبيته.", // 75-77
    )

    private val es = listOf(
        "Listo", "Trabajando", "Trabajando ...", "Iniciando OpenCode ...", "Abriendo sesión ...", "Detenido", "Error", // 1-7
        "Ajustes", "Agente", "Preguntar antes de actuar", "Pregunta antes de editar archivos o ejecutar comandos.", "Reiniciar agente", "Detener agente", // 8-13
        "Chat", "Copiar todo el chat", "Herramientas", "Registro del terminal", "Configuración", "Todo está instalado", "OpenCode aún no está instalado", // 14-20
        "Proyecto", "Ningún proyecto abierto", "Idioma", "Automático (sigue a CodeAssist)", // 21-24
        "Volver al chat", "¿En qué trabajamos hoy?", "OpenCode no está instalado", "Abrir configuración", "Escribe al agente", "Iniciando el agente ...", // 25-30
        "Foto", "Archivo", "Modelo", "Se necesita permiso", "Permitir", "Permitir una vez", "Permitir siempre", "Rechazar", "Denegar", // 31-39
        "Elegir una foto", "Elegir un archivo", "Solo gratis", "Mostrar todo", "GRATIS", "No se encontró ningún modelo gratuito. Toca «Mostrar todo».", // 40-45
        "Tokens", "Todo el tiempo", "30 días", "7 días", "Hoy", "Modelo en uso", "Predeterminado de OpenCode", // 46-52
        "OpenCode no mostró nada. Chatea primero con él y luego recarga.", // 53
        "No se encontraron fotos en DCIM, Pictures, Screenshots ni Download. Si hay fotos ahí, da a CodeAssist «Acceso a todos los archivos» (Ajustes de Android, Aplicaciones, CodeAssist, Permisos).", // 54
        "No se puede leer esta carpeta. CodeAssist podría necesitar «Acceso a todos los archivos» (Ajustes de Android, Aplicaciones, CodeAssist, Permisos).", // 55
        "Historial de chats", // 56
        "Aún no hay chats guardados.\nUn chat se guarda en cuanto envías un mensaje en él.", // 57
        "Abierto ahora", // 58
        "Instalar", "Descargar", "Reinstalar", "Un pequeño sistema Linux (unos 30 MB)", "Descarga del binario oficial (rápida, sin apt)", // 59-63
        "Agente de programación de código abierto", "Instalación antigua de Gemini CLI", // 64-65
        "Gemini CLI ya no forma parte de este complemento. Puedes quitarlo para liberar espacio.", "Quitar Gemini CLI", "Mantenimiento", // 66-68
        "Úsalas si una instalación sigue fallando. Volver a descargar y Eliminar borran todo lo instalado en Ubuntu.", // 69
        "Reparar", "Actualizar", "Volver a descargar", "Eliminar Ubuntu", "Toca de nuevo para confirmar", // 70-74
        "Terminal", "Cancelar", "Los registros aparecerán aquí cuando descargues o instales algo.", // 75-77
    )

    private val pt = listOf(
        "Pronto", "Trabalhando", "Trabalhando ...", "Iniciando o OpenCode ...", "Abrindo sessão ...", "Parado", "Falhou", // 1-7
        "Configurações", "Agente", "Perguntar antes de agir", "Pergunta antes de editar arquivos ou executar comandos.", "Reiniciar agente", "Parar agente", // 8-13
        "Chat", "Copiar o chat inteiro", "Ferramentas", "Log do terminal", "Configuração", "Tudo está instalado", "O OpenCode ainda não está instalado", // 14-20
        "Projeto", "Nenhum projeto aberto", "Idioma", "Automático (segue o CodeAssist)", // 21-24
        "Voltar ao chat", "No que vamos trabalhar hoje?", "O OpenCode não está instalado", "Abrir configuração", "Escreva para o agente", "Iniciando o agente ...", // 25-30
        "Foto", "Arquivo", "Modelo", "Permissão necessária", "Permitir", "Permitir uma vez", "Permitir sempre", "Rejeitar", "Negar", // 31-39
        "Escolher uma foto", "Escolher um arquivo", "Somente grátis", "Mostrar tudo", "GRÁTIS", "Nenhum modelo gratuito encontrado. Toque em \"Mostrar tudo\".", // 40-45
        "Tokens", "Todo o período", "30 dias", "7 dias", "Hoje", "Modelo em uso", "Padrão do OpenCode", // 46-52
        "O OpenCode não mostrou nada. Converse com ele primeiro e depois recarregue.", // 53
        "Nenhuma foto encontrada em DCIM, Pictures, Screenshots ou Download. Se há fotos lá, dê ao CodeAssist \"Acesso a todos os arquivos\" (Configurações do Android, Apps, CodeAssist, Permissões).", // 54
        "Não foi possível ler esta pasta. O CodeAssist pode precisar de \"Acesso a todos os arquivos\" (Configurações do Android, Apps, CodeAssist, Permissões).", // 55
        "Histórico de chats", // 56
        "Ainda não há chats salvos.\nUm chat é salvo assim que você envia uma mensagem nele.", // 57
        "Aberto agora", // 58
        "Instalar", "Baixar", "Reinstalar", "Um pequeno sistema Linux (cerca de 30 MB)", "Download do binário oficial (rápido, sem apt)", // 59-63
        "Agente de programação de código aberto", "Instalação antiga do Gemini CLI", // 64-65
        "O Gemini CLI não faz mais parte deste plugin. Você pode removê-lo para liberar espaço.", "Remover Gemini CLI", "Manutenção", // 66-68
        "Use estas opções se uma instalação continuar falhando. Baixar novamente e Excluir removem tudo o que foi instalado no Ubuntu.", // 69
        "Reparar", "Atualizar", "Baixar novamente", "Excluir Ubuntu", "Toque novamente para confirmar", // 70-74
        "Terminal", "Cancelar", "Os logs aparecem aqui quando você baixa ou instala algo.", // 75-77
    )

    private val ru = listOf(
        "Готово", "Работает", "Работает ...", "Запуск OpenCode ...", "Открытие сессии ...", "Остановлен", "Ошибка", // 1-7
        "Настройки", "Агент", "Спрашивать перед действием", "Спрашивает перед изменением файлов или запуском команд.", "Перезапустить агента", "Остановить агента", // 8-13
        "Чат", "Копировать весь чат", "Инструменты", "Журнал терминала", "Установка", "Всё установлено", "OpenCode ещё не установлен", // 14-20
        "Проект", "Нет открытого проекта", "Язык", "Авто (как в CodeAssist)", // 21-24
        "Назад к чату", "Над чем поработаем?", "OpenCode не установлен", "Открыть установку", "Напишите агенту", "Запуск агента ...", // 25-30
        "Фото", "Файл", "Модель", "Нужно разрешение", "Разрешить", "Разрешить один раз", "Всегда разрешать", "Отклонить", "Запретить", // 31-39
        "Выберите фото", "Выберите файл", "Только бесплатные", "Показать все", "БЕСПЛАТНО", "Бесплатных моделей не найдено. Нажмите «Показать все».", // 40-45
        "Токены", "За всё время", "30 дней", "7 дней", "Сегодня", "Используемая модель", "По умолчанию в OpenCode", // 46-52
        "OpenCode ничего не вывел. Сначала поговорите с ним, затем обновите.", // 53
        "Фото не найдены в DCIM, Pictures, Screenshots и Download. Если они там есть, дайте CodeAssist «Доступ ко всем файлам» (Настройки Android, Приложения, CodeAssist, Разрешения).", // 54
        "Не удаётся прочитать эту папку. CodeAssist может потребоваться «Доступ ко всем файлам» (Настройки Android, Приложения, CodeAssist, Разрешения).", // 55
        "История чатов", // 56
        "Сохранённых чатов пока нет.\nЧат сохраняется, как только вы отправите в нём сообщение.", // 57
        "Открыт сейчас", // 58
        "Установить", "Скачать", "Переустановить", "Небольшая система Linux (около 30 МБ)", "Официальный бинарный файл (быстро, без apt)", // 59-63
        "Агент для программирования с открытым кодом", "Старая установка Gemini CLI", // 64-65
        "Gemini CLI больше не входит в этот плагин. Его можно удалить, чтобы освободить место.", "Удалить Gemini CLI", "Обслуживание", // 66-68
        "Используйте это, если установка постоянно не удаётся. «Скачать заново» и «Удалить» стирают всё, что установлено в Ubuntu.", // 69
        "Починить", "Обновить", "Скачать заново", "Удалить Ubuntu", "Нажмите ещё раз для подтверждения", // 70-74
        "Терминал", "Отмена", "Журналы появятся здесь, когда вы что-то скачаете или установите.", // 75-77
    )

    private val zh = listOf(
        "就绪", "工作中", "工作中 ...", "正在启动 OpenCode ...", "正在打开会话 ...", "已停止", "失败", // 1-7
        "设置", "代理", "操作前询问", "编辑文件或运行命令前先询问。", "重启代理", "停止代理", // 8-13
        "聊天", "复制整个聊天", "工具", "终端日志", "安装设置", "已全部安装", "尚未安装 OpenCode", // 14-20
        "项目", "未打开项目", "语言", "自动（跟随 CodeAssist）", // 21-24
        "返回聊天", "今天做什么？", "未安装 OpenCode", "打开安装设置", "给代理发消息", "正在启动代理 ...", // 25-30
        "照片", "文件", "模型", "需要权限", "允许", "允许一次", "始终允许", "拒绝", "拒绝", // 31-39
        "选择照片", "选择文件", "仅免费", "显示全部", "免费", "未找到免费模型。请点按“显示全部”。", // 40-45
        "令牌", "全部时间", "30 天", "7 天", "今天", "正在使用的模型", "OpenCode 默认", // 46-52
        "OpenCode 没有输出内容。请先与它聊天，然后重新加载。", // 53
        "在 DCIM、Pictures、Screenshots 或 Download 中未找到照片。如果那里有照片，请授予 CodeAssist“所有文件访问权限”（Android 设置、应用、CodeAssist、权限）。", // 54
        "无法读取此文件夹。CodeAssist 可能需要“所有文件访问权限”（Android 设置、应用、CodeAssist、权限）。", // 55
        "聊天记录", // 56
        "还没有已保存的聊天。\n在聊天中发送消息后会自动保存。", // 57
        "当前打开", // 58
        "安装", "下载", "重新安装", "一个小型 Linux 系统（约 30 MB）", "官方二进制下载（快速，无需 apt）", // 59-63
        "开源编程代理", "旧的 Gemini CLI 安装", // 64-65
        "Gemini CLI 已不再属于此插件。可以删除它以释放空间。", "删除 Gemini CLI", "维护", // 66-68
        "如果安装一直失败，请使用这些选项。重新下载和删除会清除 Ubuntu 中已安装的所有内容。", // 69
        "修复", "刷新", "重新下载", "删除 Ubuntu", "再次点按以确认", // 70-74
        "终端", "取消", "下载或安装时，日志会显示在这里。", // 75-77
    )

    private val tables: Map<String, Map<String, String>> by lazy {
        mapOf("ar" to build(ar), "es" to build(es), "pt" to build(pt), "ru" to build(ru), "zh" to build(zh))
    }

    private val dyns: Map<String, Dyn> = mapOf(
        "ar" to Dyn(
            "قيد العمل {0}", "قيد التشغيل  {0}", "{0} محفوظة", "{0} رسالة · {1}", "خرج الوكيل (الرمز {0})",
            "الحالي: {0}. اختيار نموذج يعيد تشغيل الوكيل (تبقى محادثتك).", "الآن", "قبل {0} دقيقة", "قبل {0} ساعة", "قبل {0} يوم",
            "نافذة السياق:", "أقصى رد:", "رمز", "تعذّرت قراءة قائمة النماذج من OpenCode.",
        ),
        "es" to Dyn(
            "Trabajando {0}", "Ejecutando  {0}", "{0} guardados", "{0} mensajes · {1}", "El agente terminó (código {0})",
            "Ahora: {0}. Elegir un modelo reinicia el agente (tu chat se conserva).", "ahora mismo", "hace {0} min", "hace {0} h", "hace {0} d",
            "Ventana de contexto:", "respuesta máx.:", "tokens", "No se pudo leer la lista de modelos de OpenCode.",
        ),
        "pt" to Dyn(
            "Trabalhando {0}", "Executando  {0}", "{0} salvos", "{0} mensagens · {1}", "O agente encerrou (código {0})",
            "Agora: {0}. Escolher um modelo reinicia o agente (seu chat é mantido).", "agora mesmo", "há {0} min", "há {0} h", "há {0} d",
            "Janela de contexto:", "resposta máx.:", "tokens", "Não foi possível ler a lista de modelos do OpenCode.",
        ),
        "ru" to Dyn(
            "Работает {0}", "Выполняется  {0}", "Сохранено: {0}", "Сообщений: {0} · {1}", "Агент завершил работу (код {0})",
            "Сейчас: {0}. Выбор модели перезапускает агента (чат сохранится).", "только что", "{0} мин назад", "{0} ч назад", "{0} дн. назад",
            "Окно контекста:", "макс. ответ:", "токенов", "Не удалось прочитать список моделей из OpenCode.",
        ),
        "zh" to Dyn(
            "工作中 {0}", "运行中  {0}", "已保存 {0} 个", "{0} 条消息 · {1}", "代理已退出（代码 {0}）",
            "当前：{0}。选择模型会重启代理（聊天会保留）。", "刚刚", "{0} 分钟前", "{0} 小时前", "{0} 天前",
            "上下文窗口：", "最大回复：", "令牌", "无法从 OpenCode 读取模型列表。",
        ),
    )

    private val reWorking = Regex("^Working (\\d+:\\d+)$")
    private val reRunning = Regex("^Running {2}(\\d+:\\d+)$")
    private val reSaved = Regex("^(\\d+) saved$")
    private val reMessages = Regex("^(\\d+) messages · (.+)$")
    private val reExit = Regex("^Agent exited \\(code (-?\\d+)\\)$")
    private val reNow = Regex("^Now: (.*)\\. Picking a model restarts the agent \\(your chat stays\\)\\.$")
    private val reMin = Regex("^(\\d+) min ago$")
    private val reHour = Regex("^(\\d+) h ago$")
    private val reDay = Regex("^(\\d+) d ago$")

    private fun fill(template: String, a: String, b: String = ""): String = template.replace("{0}", a).replace("{1}", b)

    private fun time(d: Dyn, t: String): String {
        if (t == "just now") return d.justNow
        reMin.matchEntire(t)?.let { return fill(d.minAgo, it.groupValues[1]) }
        reHour.matchEntire(t)?.let { return fill(d.hourAgo, it.groupValues[1]) }
        reDay.matchEntire(t)?.let { return fill(d.dayAgo, it.groupValues[1]) }
        return t
    }

    /** The translation table of a built-in language, or null if [code] is not one of them. */
    fun table(code: String): Map<String, String>? = if (code in codes) tables[code] else null

    /** Texts with numbers or names inside ("Working 0:12", "3 messages · 5 min ago"). Null when [s] is not such a text. */
    fun dynamic(code: String, s: String): String? {
        val d = dyns[code] ?: return null
        reWorking.matchEntire(s)?.let { return fill(d.working, it.groupValues[1]) }
        reRunning.matchEntire(s)?.let { return fill(d.running, it.groupValues[1]) }
        reSaved.matchEntire(s)?.let { return fill(d.saved, it.groupValues[1]) }
        reExit.matchEntire(s)?.let { return fill(d.exited, it.groupValues[1]) }
        reNow.matchEntire(s)?.let { return fill(d.now, it.groupValues[1]) }
        reMessages.matchEntire(s)?.let {
            val parts = it.groupValues[2].split(" · ")
            val rest = parts.drop(1).joinToString("") { p -> " · $p" }
            return fill(d.messages, it.groupValues[1], time(d, parts.first()) + rest)
        }
        if (s.startsWith("Context window:")) {
            return s.replace("Context window:", d.contextWindow).replace("max reply:", d.maxReply).replace("tokens", d.tokens)
        }
        if (s.startsWith("Could not read the model list from OpenCode.")) {
            return d.modelFail + s.removePrefix("Could not read the model list from OpenCode.")
        }
        return null
    }
}
