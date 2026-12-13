package com.sonicflow

import android.content.Context

/** Shared by the foreground UI and connection pop-up service. */
object SonicLocale {
    data class Language(val id: String, val label: String, val locale: String?)
    val languages = listOf(
        Language("system", "System language", null),
        Language("pt-BR", "Português (Brasil)", "pt-BR"),
        Language("pt-AO", "Português (Angola)", "pt-AO"),
        Language("pt-CV", "Português (Cabo Verde)", "pt-CV"),
        Language("pt-MZ", "Português (Moçambique)", "pt-MZ"),
        Language("kea", "Kriolu", "kea"),
        Language("en", "English", "en"), Language("zh", "中文", "zh-CN"),
        Language("ko", "한국어", "ko"), Language("ja", "日本語", "ja"),
        Language("ru", "Русский", "ru"), Language("af", "Afrikaans", "af"),
        Language("kmb", "Kimbundu", "kmb")
    )
    fun selected(context: Context): String = context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE).getString("app_language", "system") ?: "system"
    fun text(context: Context, source: String): String {
        val id = selected(context)
        val language = if (id == "system") context.resources.configuration.locales[0].language
            else languages.firstOrNull { it.id == id }?.locale?.substringBefore('-') ?: "en"
        gattTranslations[language]?.get(source)?.let { return it }
        if (language == "pt") return source
        return visualStyleTranslations[language]?.get(source) ?: buttonTranslations[language]?.get(source) ?: onboardingTranslations[language]?.get(source) ?: setupTranslations[language]?.get(source) ?: featureTranslations[language]?.get(source) ?: uiTranslations[language]?.get(source) ?: additionalTranslations[language]?.get(source) ?: translations[language]?.get(source) ?: AutoPowerOffTranslations.localized[language]?.get(source) ?: FindExperienceTranslations.localized[language]?.get(source) ?: FindRedesignTranslations.localized[language]?.get(source) ?: NowBarTranslations.localized[language]?.takeIf { source == NowBarTranslations.description } ?: buttonTranslations["en"]?.get(source) ?: onboardingTranslations["en"]?.get(source) ?: FindRedesignTranslations.english[source] ?: FindHeadphoneTranslations.english[source] ?: AutoPowerOffTranslations.english[source] ?: FindExperienceTranslations.english[source] ?: source
    }

    private val gattTranslations = mapOf(
        "en" to mapOf("Reconectar automaticamente" to "Reconnect automatically", "Conectar ao QCY H3 quando estiver disponível" to "Connect to QCY H3 when available", "Liberar fone" to "Release headphones", "Conectar aqui" to "Connect here", "Fone liberado para outro aparelho" to "Headphones released for another device", "O Bluetooth e o áudio continuam ativos." to "Bluetooth and audio remain active.", "Conectando ao QCY H3…" to "Connecting to QCY H3…"),
        "zh" to mapOf("Reconectar automaticamente" to "自动重新连接", "Conectar ao QCY H3 quando estiver disponível" to "QCY H3 可用时自动连接", "Liberar fone" to "释放耳机", "Conectar aqui" to "在此连接", "Fone liberado para outro aparelho" to "耳机已释放，可连接其他设备", "O Bluetooth e o áudio continuam ativos." to "蓝牙和音频仍保持开启。", "Conectando ao QCY H3…" to "正在连接 QCY H3…"),
        "ko" to mapOf("Reconectar automaticamente" to "자동으로 다시 연결", "Conectar ao QCY H3 quando estiver disponível" to "QCY H3을 사용할 수 있을 때 연결", "Liberar fone" to "헤드폰 연결 해제", "Conectar aqui" to "여기에 연결", "Fone liberado para outro aparelho" to "다른 기기에서 연결할 수 있도록 해제됨", "O Bluetooth e o áudio continuam ativos." to "Bluetooth와 오디오는 계속 활성화됩니다.", "Conectando ao QCY H3…" to "QCY H3에 연결 중…"),
        "ja" to mapOf("Reconectar automaticamente" to "自動再接続", "Conectar ao QCY H3 quando estiver disponível" to "QCY H3が利用可能になったら接続", "Liberar fone" to "ヘッドホンを解放", "Conectar aqui" to "ここに接続", "Fone liberado para outro aparelho" to "ヘッドホンを他のデバイス用に解放しました", "O Bluetooth e o áudio continuam ativos." to "Bluetoothと音声は引き続き有効です。", "Conectando ao QCY H3…" to "QCY H3に接続中…"),
        "ru" to mapOf("Reconectar automaticamente" to "Автоподключение", "Conectar ao QCY H3 quando estiver disponível" to "Подключаться к QCY H3, когда он доступен", "Liberar fone" to "Освободить наушники", "Conectar aqui" to "Подключить здесь", "Fone liberado para outro aparelho" to "Наушники освобождены для другого устройства", "O Bluetooth e o áudio continuam ativos." to "Bluetooth и аудио остаются включёнными.", "Conectando ao QCY H3…" to "Подключение к QCY H3…"),
        "af" to mapOf("Reconectar automaticamente" to "Koppel outomaties weer", "Conectar ao QCY H3 quando estiver disponível" to "Koppel aan QCY H3 wanneer beskikbaar", "Liberar fone" to "Maak oorfone vry", "Conectar aqui" to "Koppel hier", "Fone liberado para outro aparelho" to "Oorfone is vir 'n ander toestel vrygestel", "O Bluetooth e o áudio continuam ativos." to "Bluetooth en oudio bly aktief.", "Conectando ao QCY H3…" to "Koppel aan QCY H3…"),
        "kea" to mapOf("Reconectar automaticamente" to "Liga di novu automaticamente", "Conectar ao QCY H3 quando estiver disponível" to "Liga ku QCY H3 ora el sta disponível", "Liberar fone" to "Liberta auscultador", "Conectar aqui" to "Liga li", "Fone liberado para outro aparelho" to "Auscultador sta liberadu pa otu aparelho", "O Bluetooth e o áudio continuam ativos." to "Bluetooth y áudio ta kontinua ativu.", "Conectando ao QCY H3…" to "Ta liga ku QCY H3…"),
        "kmb" to mapOf("Reconectar automaticamente" to "Kukwatulula kexile", "Conectar ao QCY H3 quando estiver disponível" to "Kukwatulula QCY H3 mu kala", "Liberar fone" to "Kusolola mafoni", "Conectar aqui" to "Kukwatulula apa", "Fone liberado para outro aparelho" to "Mafoni asolola kwa akexile", "O Bluetooth e o áudio continuam ativos." to "Bluetooth ni audio akexile", "Conectando ao QCY H3…" to "Kukwatulula QCY H3…")
    )
    private val buttonTranslations = mapOf(
        "en" to mapOf(
            "clique" to "click", "cliques" to "clicks", "Reproduzir / pausar" to "Play / pause", "Assistente de voz" to "Voice assistant", "Nenhuma ação" to "No action", "Aumentar volume" to "Increase volume", "Diminuir volume" to "Decrease volume", "Faixa anterior" to "Previous track", "Próxima faixa" to "Next track", "Modo Gamer" to "Game mode", "Alternar ANC" to "Toggle ANC"
        ),
        "zh" to mapOf(
            "clique" to "次点击", "cliques" to "次点击", "Reproduzir / pausar" to "播放 / 暂停", "Assistente de voz" to "语音助手", "Nenhuma ação" to "无操作", "Aumentar volume" to "提高音量", "Diminuir volume" to "降低音量", "Faixa anterior" to "上一首", "Próxima faixa" to "下一首", "Modo Gamer" to "游戏模式", "Alternar ANC" to "切换降噪"
        ),
        "ko" to mapOf(
            "clique" to "회 클릭", "cliques" to "회 클릭", "Reproduzir / pausar" to "재생 / 일시정지", "Assistente de voz" to "음성 비서", "Nenhuma ação" to "동작 없음", "Aumentar volume" to "볼륨 높이기", "Diminuir volume" to "볼륨 낮추기", "Faixa anterior" to "이전 곡", "Próxima faixa" to "다음 곡", "Modo Gamer" to "게임 모드", "Alternar ANC" to "ANC 전환"
        ),
        "ja" to mapOf(
            "clique" to "回クリック", "cliques" to "回クリック", "Reproduzir / pausar" to "再生 / 一時停止", "Assistente de voz" to "音声アシスタント", "Nenhuma ação" to "操作なし", "Aumentar volume" to "音量を上げる", "Diminuir volume" to "音量を下げる", "Faixa anterior" to "前の曲", "Próxima faixa" to "次の曲", "Modo Gamer" to "ゲームモード", "Alternar ANC" to "ANCを切り替え"
        ),
        "ru" to mapOf(
            "clique" to "нажатие", "cliques" to "нажатия", "Reproduzir / pausar" to "Воспроизведение / пауза", "Assistente de voz" to "Голосовой помощник", "Nenhuma ação" to "Нет действия", "Aumentar volume" to "Увеличить громкость", "Diminuir volume" to "Уменьшить громкость", "Faixa anterior" to "Предыдущий трек", "Próxima faixa" to "Следующий трек", "Modo Gamer" to "Игровой режим", "Alternar ANC" to "Переключить ANC"
        ),
        "af" to mapOf(
            "clique" to "klik", "cliques" to "klikke", "Reproduzir / pausar" to "Speel / breek", "Assistente de voz" to "Stemassistent", "Nenhuma ação" to "Geen aksie", "Aumentar volume" to "Verhoog volume", "Diminuir volume" to "Verlaag volume", "Faixa anterior" to "Vorige snit", "Próxima faixa" to "Volgende snit", "Modo Gamer" to "Speletjiemodus", "Alternar ANC" to "Wissel ANC"
        ),
        "kea" to mapOf(
            "clique" to "klik", "cliques" to "klikes", "Reproduzir / pausar" to "Toka / para", "Assistente de voz" to "Asistenti di voz", "Nenhuma ação" to "Ninhun ason", "Aumentar volume" to "Aumenta volume", "Diminuir volume" to "Diminui volume", "Faixa anterior" to "Faixa anterior", "Próxima faixa" to "Proxima faixa", "Modo Gamer" to "Modu di jogu", "Alternar ANC" to "Troka ANC"
        ),
        "kmb" to mapOf(
            "clique" to "kukuta", "cliques" to "makukuta", "Reproduzir / pausar" to "Tanga / yimisa", "Assistente de voz" to "Mwanji wa izwi", "Nenhuma ação" to "Kuma kiame", "Aumentar volume" to "Kukwata som", "Diminuir volume" to "Kusota som", "Faixa anterior" to "Kizongolo kia kubanga", "Próxima faixa" to "Kizongolo kia kulonda", "Modo Gamer" to "Modu wa izuwa", "Alternar ANC" to "Tudilu ANC"
        )
    )
    private val onboardingTranslations = mapOf(
        "en" to mapOf(
            "Bem-vindo ao SonicFlow" to "Welcome to SonicFlow", "Apoie este projeto" to "Support this project", "Conecte seu QCY H3 e personalize os controles de som em um só lugar." to "Connect your QCY H3 and customize its sound controls in one place.",
            "Ajude a investir neste e em novos projetos. Toque em um dado para copiá-lo." to "Help fund this and future projects. Tap a detail to copy it.", "Controle o cancelamento de ruído" to "Control noise cancellation", "Veja o pop-up de conexão" to "See the connection pop-up", "Permissões" to "Permissions", "Ative o modo gamer" to "Turn on game mode", "Controle o ANC nas notificações ao vivo" to "Control ANC in live notifications", "Escolha um nome divertido para seu fone" to "Choose a fun name for your headphones",
            "Alterne entre Off, Transparência, Adaptive e Cancelamento de ruído." to "Switch between Off, Transparency, Adaptive, and Noise cancellation.", "O pop-up mostra rapidamente quando o fone se conecta." to "The pop-up quickly shows when your headphones connect.", "Conceda acesso ao Bluetooth, às notificações e aos recursos do SonicFlow." to "Allow access to Bluetooth, notifications, and SonicFlow features.", "Reduza a latência do áudio para jogar." to "Reduce audio latency while gaming.", "Mude o modo ANC diretamente pela notificação ao vivo enquanto o fone estiver conectado." to "Change ANC mode from the live notification while your headphones are connected.", "Dê ao QCY H3 um nome que combine com você." to "Give your QCY H3 a name that suits you.",
            "Bluetooth e dispositivos próximos • Permitido" to "Bluetooth and nearby devices • Allowed", "Bluetooth e dispositivos próximos • Necessário" to "Bluetooth and nearby devices • Needed", "Conceder permissões" to "Grant permissions", "As notificações também serão solicitadas." to "Notification permission will also be requested.", "Permitir pop-up sobre outros apps" to "Allow pop-up over other apps", "Nome do fone" to "Headphone name", "Continuar" to "Continue", "Ignorar" to "Skip",
            "Segure o botão de ligar" to "Hold the power button", "Segure até a luz piscar em azul" to "Hold until the light flashes blue", "Segure o botão de ligar por 3 a 5 segundos até a luz piscar em azul. Depois, selecione o fone na lista." to "Hold the power button for 3 to 5 seconds until the light flashes blue. Then select the headphones from the list.", "Ilustração animada: segure o botão de ligar do QCY H3 até o LED piscar em azul." to "Animated illustration: hold the QCY H3 power button until the LED flashes blue.",
            "O nome será exibido no SonicFlow e enviado ao fone ao conectar." to "This name appears in SonicFlow and is sent to the headphones when they connect.", "Editar nome" to "Edit name", "Limpar nome" to "Clear name", "Fone de ouvido inclinado emitindo ondas sonoras" to "Angled headphones with sound waves"
        ),
        "zh" to mapOf("Bem-vindo ao SonicFlow" to "欢迎使用 SonicFlow", "Apoie este projeto" to "支持此项目", "Controle o cancelamento de ruído" to "控制降噪", "Veja o pop-up de conexão" to "查看连接弹窗", "Permissões" to "权限", "Ative o modo gamer" to "开启游戏模式", "Controle o ANC nas notificações ao vivo" to "通过实时通知控制 ANC", "Escolha um nome divertido para seu fone" to "为耳机取个有趣的名字", "Continuar" to "继续", "Ignorar" to "跳过", "Segure o botão de ligar" to "按住电源键", "Segure até a luz piscar em azul" to "按住直到蓝灯闪烁", "Nome do fone" to "耳机名称"),
        "ja" to mapOf("Bem-vindo ao SonicFlow" to "SonicFlow へようこそ", "Apoie este projeto" to "このプロジェクトを応援", "Controle o cancelamento de ruído" to "ノイズキャンセリングを操作", "Veja o pop-up de conexão" to "接続ポップアップを確認", "Permissões" to "権限", "Ative o modo gamer" to "ゲームモードを有効化", "Controle o ANC nas notificações ao vivo" to "ライブ通知で ANC を操作", "Escolha um nome divertido para seu fone" to "ヘッドホンに楽しい名前を付ける", "Continuar" to "続行", "Ignorar" to "スキップ", "Segure o botão de ligar" to "電源ボタンを長押し", "Segure até a luz piscar em azul" to "青く点滅するまで長押し", "Nome do fone" to "ヘッドホン名"),
        "ko" to mapOf("Bem-vindo ao SonicFlow" to "SonicFlow에 오신 것을 환영합니다", "Apoie este projeto" to "프로젝트 후원하기", "Controle o cancelamento de ruído" to "노이즈 캔슬링 제어", "Veja o pop-up de conexão" to "연결 팝업 보기", "Permissões" to "권한", "Ative o modo gamer" to "게임 모드 켜기", "Controle o ANC nas notificações ao vivo" to "실시간 알림에서 ANC 제어", "Escolha um nome divertido para seu fone" to "헤드폰에 재미있는 이름 붙이기", "Continuar" to "계속", "Ignorar" to "건너뛰기", "Segure o botão de ligar" to "전원 버튼을 길게 누르세요", "Segure até a luz piscar em azul" to "파란불이 깜박일 때까지 누르세요", "Nome do fone" to "헤드폰 이름"),
        "ru" to mapOf("Bem-vindo ao SonicFlow" to "Добро пожаловать в SonicFlow", "Apoie este projeto" to "Поддержать проект", "Controle o cancelamento de ruído" to "Управление шумоподавлением", "Veja o pop-up de conexão" to "Посмотрите окно подключения", "Permissões" to "Разрешения", "Ative o modo gamer" to "Включите игровой режим", "Controle o ANC nas notificações ao vivo" to "Управляйте ANC в уведомлении", "Escolha um nome divertido para seu fone" to "Придумайте имя наушникам", "Continuar" to "Продолжить", "Ignorar" to "Пропустить", "Segure o botão de ligar" to "Удерживайте кнопку питания", "Segure até a luz piscar em azul" to "Удерживайте до синего мигания", "Nome do fone" to "Имя наушников"),
        "af" to mapOf("Bem-vindo ao SonicFlow" to "Welkom by SonicFlow", "Apoie este projeto" to "Ondersteun hierdie projek", "Controle o cancelamento de ruído" to "Beheer geraaskansellasie", "Veja o pop-up de conexão" to "Sien die verbindingsopspringvenster", "Permissões" to "Toestemmings", "Ative o modo gamer" to "Skakel speletjiemodus aan", "Controle o ANC nas notificações ao vivo" to "Beheer ANC in regstreekse kennisgewings", "Escolha um nome divertido para seu fone" to "Kies ’n prettige naam vir jou oorfone", "Continuar" to "Gaan voort", "Ignorar" to "Slaan oor", "Segure o botão de ligar" to "Hou die aan/af-knoppie in", "Segure até a luz piscar em azul" to "Hou in totdat die lig blou flikker", "Nome do fone" to "Oorf oonnaam"),
        "kmb" to mapOf("Bem-vindo ao SonicFlow" to "Wam benvindu na SonicFlow", "Apoie este projeto" to "Apoia es projetu", "Controle o cancelamento de ruído" to "Kontrola cancelamentu di barulhu", "Veja o pop-up de conexão" to "Odja avizu di ligason", "Permissões" to "Permison", "Ative o modo gamer" to "Liga modu di jogu", "Controle o ANC nas notificações ao vivo" to "Kontrola ANC na notifikason", "Escolha um nome divertido para seu fone" to "Skodji un nomi divertidu pa bo auskultador", "Continuar" to "Kontinua", "Ignorar" to "Salta", "Segure o botão de ligar" to "Prende boton di liga", "Segure até a luz piscar em azul" to "Prende ti lus piska azul", "Nome do fone" to "Nom di auskultador")
    )
    private val setupTranslations = mapOf(
        "en" to mapOf(
            "Botões" to "Buttons",
            "Personalize os botões do QCY H3" to "Customize the QCY H3 buttons.", "Multifunção" to "Multifunction", "Volume +" to "Volume +", "Volume −" to "Volume −",
            "Toque em um botão do QCY H3 para personalizar as ações." to "Tap a QCY H3 button to customize its actions.",
            "Selecionar botão multifunção" to "Select multifunction button", "Selecionar Volume mais" to "Select volume up", "Selecionar Volume menos" to "Select volume down",
            "Esquecer" to "Forget", "Esquecer QCY H3?" to "Forget QCY H3?", "Cancelar" to "Cancel",
            "Remover as informações deste fone do SonicFlow." to "Remove this headset's information from SonicFlow.",
            "Isso apaga do SonicFlow o nome, as ações dos botões e os dados de conexão deste fone. O pareamento do Android continua salvo." to "This removes the headset name, button actions, and connection details from SonicFlow. Android pairing stays saved.",
            "Emparelhar QCY H3" to "Pair QCY H3", "Permissão Bluetooth necessária para procurar o QCY H3." to "Bluetooth permission is needed to find QCY H3.",
            "QCY H3 encontrado" to "QCY H3 found", "Não foi possível iniciar a busca Bluetooth." to "Bluetooth search could not start.",
            "Ainda não encontrei o QCY H3." to "QCY H3 has not been found yet.", "Ligue o fone e mantenha-o perto do celular." to "Turn on the headset and keep it near your phone.",
            "Permitir Bluetooth" to "Allow Bluetooth", "Buscar novamente" to "Search again", "Fones de ouvido" to "Headphones",
            "Nenhum QCY H3 configurado" to "No QCY H3 set up", "Aguardando a seleção de um QCY H3" to "Waiting for you to select a QCY H3",
            "Selecione um QCY H3 para conectar" to "Select a QCY H3 to connect", "O QCY H3 foi esquecido no SonicFlow" to "QCY H3 was forgotten in SonicFlow"
        ),
        "zh" to mapOf(
            "Botões" to "按键",
            "Personalize os botões do QCY H3" to "自定义 QCY H3 按键。", "Multifunção" to "多功能键", "Volume +" to "音量 +", "Volume −" to "音量 −",
            "Toque em um botão do QCY H3 para personalizar as ações." to "轻触 QCY H3 按键以自定义其操作。",
            "Selecionar botão multifunção" to "选择多功能键", "Selecionar Volume mais" to "选择音量加", "Selecionar Volume menos" to "选择音量减",
            "Esquecer" to "忘记", "Esquecer QCY H3?" to "忘记 QCY H3？", "Cancelar" to "取消",
            "Remover as informações deste fone do SonicFlow." to "从 SonicFlow 中移除此耳机的信息。",
            "Isso apaga do SonicFlow o nome, as ações dos botões e os dados de conexão deste fone. O pareamento do Android continua salvo." to "这会从 SonicFlow 删除耳机名称、按键操作和连接信息。Android 配对仍会保留。",
            "Emparelhar QCY H3" to "配对 QCY H3", "Permissão Bluetooth necessária para procurar o QCY H3." to "查找 QCY H3 需要蓝牙权限。",
            "QCY H3 encontrado" to "已找到 QCY H3", "Não foi possível iniciar a busca Bluetooth." to "无法开始蓝牙搜索。",
            "Ainda não encontrei o QCY H3." to "尚未找到 QCY H3。", "Ligue o fone e mantenha-o perto do celular." to "打开耳机并将其靠近手机。",
            "Permitir Bluetooth" to "允许蓝牙", "Buscar novamente" to "重新搜索", "Fones de ouvido" to "耳机",
            "Nenhum QCY H3 configurado" to "尚未设置 QCY H3", "Aguardando a seleção de um QCY H3" to "等待选择 QCY H3",
            "Selecione um QCY H3 para conectar" to "选择要连接的 QCY H3", "O QCY H3 foi esquecido no SonicFlow" to "已在 SonicFlow 中忘记 QCY H3"
        ),
        "ko" to mapOf(
            "Botões" to "버튼",
            "Personalize os botões do QCY H3" to "QCY H3 버튼을 사용자 지정하세요.", "Multifunção" to "다기능", "Volume +" to "볼륨 +", "Volume −" to "볼륨 −",
            "Toque em um botão do QCY H3 para personalizar as ações." to "QCY H3 버튼을 눌러 동작을 사용자 지정하세요.",
            "Selecionar botão multifunção" to "다기능 버튼 선택", "Selecionar Volume mais" to "볼륨 크게 선택", "Selecionar Volume menos" to "볼륨 작게 선택",
            "Esquecer" to "삭제", "Esquecer QCY H3?" to "QCY H3를 삭제할까요?", "Cancelar" to "취소",
            "Remover as informações deste fone do SonicFlow." to "SonicFlow에서 이 헤드폰 정보를 삭제합니다.",
            "Isso apaga do SonicFlow o nome, as ações dos botões e os dados de conexão deste fone. O pareamento do Android continua salvo." to "SonicFlow에서 헤드폰 이름, 버튼 동작 및 연결 정보를 삭제합니다. Android 페어링은 유지됩니다.",
            "Emparelhar QCY H3" to "QCY H3 페어링", "Permissão Bluetooth necessária para procurar o QCY H3." to "QCY H3를 찾으려면 Bluetooth 권한이 필요합니다.",
            "QCY H3 encontrado" to "QCY H3를 찾았습니다", "Não foi possível iniciar a busca Bluetooth." to "Bluetooth 검색을 시작할 수 없습니다.",
            "Ainda não encontrei o QCY H3." to "아직 QCY H3를 찾지 못했습니다.", "Ligue o fone e mantenha-o perto do celular." to "헤드폰을 켜고 휴대전화 가까이에 두세요.",
            "Permitir Bluetooth" to "Bluetooth 허용", "Buscar novamente" to "다시 검색", "Fones de ouvido" to "헤드폰",
            "Nenhum QCY H3 configurado" to "설정된 QCY H3 없음", "Aguardando a seleção de um QCY H3" to "QCY H3 선택 대기 중",
            "Selecione um QCY H3 para conectar" to "연결할 QCY H3를 선택하세요", "O QCY H3 foi esquecido no SonicFlow" to "SonicFlow에서 QCY H3를 삭제했습니다"
        ),
        "ja" to mapOf(
            "Botões" to "ボタン",
            "Personalize os botões do QCY H3" to "QCY H3のボタンをカスタマイズ。", "Multifunção" to "多機能", "Volume +" to "音量 +", "Volume −" to "音量 −",
            "Toque em um botão do QCY H3 para personalizar as ações." to "QCY H3のボタンをタップして操作をカスタマイズします。",
            "Selecionar botão multifunção" to "多機能ボタンを選択", "Selecionar Volume mais" to "音量アップを選択", "Selecionar Volume menos" to "音量ダウンを選択",
            "Esquecer" to "削除", "Esquecer QCY H3?" to "QCY H3を削除しますか？", "Cancelar" to "キャンセル",
            "Remover as informações deste fone do SonicFlow." to "SonicFlowからこのヘッドホンの情報を削除します。",
            "Isso apaga do SonicFlow o nome, as ações dos botões e os dados de conexão deste fone. O pareamento do Android continua salvo." to "SonicFlowから名前、ボタン操作、接続情報を削除します。Androidのペア設定は保持されます。",
            "Emparelhar QCY H3" to "QCY H3をペア設定", "Permissão Bluetooth necessária para procurar o QCY H3." to "QCY H3を検索するにはBluetooth権限が必要です。",
            "QCY H3 encontrado" to "QCY H3が見つかりました", "Não foi possível iniciar a busca Bluetooth." to "Bluetooth検索を開始できませんでした。",
            "Ainda não encontrei o QCY H3." to "QCY H3がまだ見つかりません。", "Ligue o fone e mantenha-o perto do celular." to "ヘッドホンの電源を入れ、スマートフォンの近くに置いてください。",
            "Permitir Bluetooth" to "Bluetoothを許可", "Buscar novamente" to "再検索", "Fones de ouvido" to "ヘッドホン",
            "Nenhum QCY H3 configurado" to "QCY H3が未設定です", "Aguardando a seleção de um QCY H3" to "QCY H3の選択を待っています",
            "Selecione um QCY H3 para conectar" to "接続するQCY H3を選択してください", "O QCY H3 foi esquecido no SonicFlow" to "SonicFlowからQCY H3を削除しました"
        ),
        "ru" to mapOf(
            "Botões" to "Кнопки",
            "Personalize os botões do QCY H3" to "Настройте кнопки QCY H3.", "Multifunção" to "Многофункциональная", "Volume +" to "Громкость +", "Volume −" to "Громкость −",
            "Toque em um botão do QCY H3 para personalizar as ações." to "Нажмите кнопку QCY H3, чтобы настроить её действия.",
            "Selecionar botão multifunção" to "Выбрать многофункциональную кнопку", "Selecionar Volume mais" to "Выбрать увеличение громкости", "Selecionar Volume menos" to "Выбрать уменьшение громкости",
            "Esquecer" to "Забыть", "Esquecer QCY H3?" to "Забыть QCY H3?", "Cancelar" to "Отмена",
            "Remover as informações deste fone do SonicFlow." to "Удалить сведения об этих наушниках из SonicFlow.",
            "Isso apaga do SonicFlow o nome, as ações dos botões e os dados de conexão deste fone. O pareamento do Android continua salvo." to "Имя, действия кнопок и данные подключения будут удалены из SonicFlow. Сопряжение Android останется.",
            "Emparelhar QCY H3" to "Подключение QCY H3", "Permissão Bluetooth necessária para procurar o QCY H3." to "Для поиска QCY H3 требуется разрешение Bluetooth.",
            "QCY H3 encontrado" to "QCY H3 найден", "Não foi possível iniciar a busca Bluetooth." to "Не удалось начать поиск Bluetooth.",
            "Ainda não encontrei o QCY H3." to "QCY H3 пока не найден.", "Ligue o fone e mantenha-o perto do celular." to "Включите наушники и держите их рядом с телефоном.",
            "Permitir Bluetooth" to "Разрешить Bluetooth", "Buscar novamente" to "Искать снова", "Fones de ouvido" to "Наушники",
            "Nenhum QCY H3 configurado" to "QCY H3 не настроен", "Aguardando a seleção de um QCY H3" to "Ожидание выбора QCY H3",
            "Selecione um QCY H3 para conectar" to "Выберите QCY H3 для подключения", "O QCY H3 foi esquecido no SonicFlow" to "QCY H3 удалён из SonicFlow"
        ),
        "af" to mapOf(
            "Botões" to "Knoppies",
            "Personalize os botões do QCY H3" to "Pasmaak die QCY H3-knoppies.", "Multifunção" to "Multifunksie", "Volume +" to "Volume +", "Volume −" to "Volume −",
            "Toque em um botão do QCY H3 para personalizar as ações." to "Tik 'n QCY H3-knoppie om sy aksies aan te pas.",
            "Selecionar botão multifunção" to "Kies multifunksieknoppie", "Selecionar Volume mais" to "Kies volume harder", "Selecionar Volume menos" to "Kies volume sagter",
            "Esquecer" to "Vergeet", "Esquecer QCY H3?" to "Vergeet QCY H3?", "Cancelar" to "Kanselleer",
            "Remover as informações deste fone do SonicFlow." to "Verwyder hierdie oorfone se inligting uit SonicFlow.",
            "Isso apaga do SonicFlow o nome, as ações dos botões e os dados de conexão deste fone. O pareamento do Android continua salvo." to "Dit verwyder die naam, knoppie-aksies en verbindingsdata uit SonicFlow. Android-paring bly behoue.",
            "Emparelhar QCY H3" to "Koppel QCY H3", "Permissão Bluetooth necessária para procurar o QCY H3." to "Bluetooth-toestemming is nodig om QCY H3 te soek.",
            "QCY H3 encontrado" to "QCY H3 gevind", "Não foi possível iniciar a busca Bluetooth." to "Kon nie Bluetooth-soektog begin nie.",
            "Ainda não encontrei o QCY H3." to "QCY H3 is nog nie gevind nie.", "Ligue o fone e mantenha-o perto do celular." to "Skakel die oorfone aan en hou dit naby jou foon.",
            "Permitir Bluetooth" to "Laat Bluetooth toe", "Buscar novamente" to "Soek weer", "Fones de ouvido" to "Oorfone",
            "Nenhum QCY H3 configurado" to "Geen QCY H3 opgestel nie", "Aguardando a seleção de um QCY H3" to "Wag vir QCY H3-keuse",
            "Selecione um QCY H3 para conectar" to "Kies 'n QCY H3 om te koppel", "O QCY H3 foi esquecido no SonicFlow" to "QCY H3 is in SonicFlow vergeet"
        ),
        "kea" to mapOf(
            "Botões" to "Botons",
            "Personalize os botões do QCY H3" to "Personaliza botons di QCY H3.", "Multifunção" to "Multifunson", "Volume +" to "Volumi +", "Volume −" to "Volumi −",
            "Toque em um botão do QCY H3 para personalizar as ações." to "Toka un boton di QCY H3 pa personaliza ses aksion.",
            "Selecionar botão multifunção" to "Skodje boton multifunson", "Selecionar Volume mais" to "Skodje subi volumi", "Selecionar Volume menos" to "Skodje baxa volumi",
            "Esquecer" to "Skese", "Esquecer QCY H3?" to "Skese QCY H3?", "Cancelar" to "Kansela",
            "Remover as informações deste fone do SonicFlow." to "Kita informason di es fones na SonicFlow.",
            "Isso apaga do SonicFlow o nome, as ações dos botões e os dados de conexão deste fone. O pareamento do Android continua salvo." to "Es ta apaga nomi, aksion di botons y konexon di SonicFlow. Pareamentu Android ta fika.",
            "Emparelhar QCY H3" to "Pareá QCY H3", "Permissão Bluetooth necessária para procurar o QCY H3." to "Permison Bluetooth ta mesti pa buska QCY H3.",
            "QCY H3 encontrado" to "QCY H3 atxadu", "Não foi possível iniciar a busca Bluetooth." to "N ka da pa kumesa buska Bluetooth.",
            "Ainda não encontrei o QCY H3." to "N inda ka atxa QCY H3.", "Ligue o fone e mantenha-o perto do celular." to "Liga fones y dexa-l pertu di telemovel.",
            "Permitir Bluetooth" to "Permiti Bluetooth", "Buscar novamente" to "Buska ôtu bês", "Fones de ouvido" to "Fones",
            "Nenhum QCY H3 configurado" to "Ninhun QCY H3 konfiguradu", "Aguardando a seleção de um QCY H3" to "Sta spera pa skodje QCY H3",
            "Selecione um QCY H3 para conectar" to "Skodje QCY H3 pa liga", "O QCY H3 foi esquecido no SonicFlow" to "QCY H3 skesidu na SonicFlow"
        ),
        "kmb" to mapOf(
            "Botões" to "Makuami",
            "Personalize os botões do QCY H3" to "Tumbula makuami a QCY H3.", "Multifunção" to "Makuami mingi", "Volume +" to "Som +", "Volume −" to "Som −",
            "Toque em um botão do QCY H3 para personalizar as ações." to "Tota ku makuami a QCY H3 pa kutumbula mafungulu.",
            "Selecionar botão multifunção" to "Sola makuami mingi", "Selecionar Volume mais" to "Sola som ya kukwela", "Selecionar Volume menos" to "Sola som ya kukuluka",
            "Esquecer" to "Kukosoka", "Esquecer QCY H3?" to "Kukosoka QCY H3?", "Cancelar" to "Kusukisa",
            "Remover as informações deste fone do SonicFlow." to "Kusola malongi a kifoni mu SonicFlow.",
            "Isso apaga do SonicFlow o nome, as ações dos botões e os dados de conexão deste fone. O pareamento do Android continua salvo." to "Eyi isola dijina, makuami, ne malongi a kukwata mu SonicFlow. Kukwata kwa Android kwasala.",
            "Emparelhar QCY H3" to "Kukwata QCY H3", "Permissão Bluetooth necessária para procurar o QCY H3." to "Kusoneka Bluetooth kyakolela pa kusolola QCY H3.",
            "QCY H3 encontrado" to "QCY H3 imonekene", "Não foi possível iniciar a busca Bluetooth." to "Kima kyakolela kutatula Bluetooth.",
            "Ainda não encontrei o QCY H3." to "Kima kyasola QCY H3.", "Ligue o fone e mantenha-o perto do celular." to "Kwatila kifoni ne kusala kyakufupi na telefone.",
            "Permitir Bluetooth" to "Kusoneka Bluetooth", "Buscar novamente" to "Kusolola kasyena", "Fones de ouvido" to "Mafoni",
            "Nenhum QCY H3 configurado" to "QCY H3 kima kyavangula", "Aguardando a seleção de um QCY H3" to "Kusala QCY H3 kyakutanda",
            "Selecione um QCY H3 para conectar" to "Sola QCY H3 pa kukwata", "O QCY H3 foi esquecido no SonicFlow" to "QCY H3 wakosoka mu SonicFlow"
        )
    )
    private val featureTranslations = mapOf(
        "en" to mapOf(
            "Mais opções" to "More options", "Adicionar fones e buds" to "Add headphones and buds", "Gerenciar seus aparelhos" to "Manage your devices",
            "Nenhum fone QCY pareado encontrado." to "No paired QCY headphones found.", "Selecione um aparelho QCY pareado para gerenciar." to "Select a paired QCY device to manage it.",
            "Toque para conectar e controlar" to "Tap to connect and control", "Intensidade do ANC" to "ANC intensity", "Baixa" to "Low", "Média" to "Medium", "Alta" to "High",
            "Seu QCY H3 está pronto" to "Your QCY H3 is ready", "Veja o que você pode personalizar no SonicFlow." to "See what you can customize in SonicFlow.",
            "Escolha ANC, transparência ou modo adaptativo." to "Choose ANC, transparency, or adaptive mode.", "Ajuste o som ao seu gosto." to "Tune the sound to your liking.",
            "Personalize os controles físicos do H3." to "Customize the H3's physical controls.", "Configurar" to "Set up", "Continuar" to "Continue",
            "Emparelhado e pronto para conectar." to "Paired and ready to connect.", "Imagem do QCY H3" to "QCY H3 image"
        ),
        "zh" to mapOf(
            "Mais opções" to "更多选项", "Adicionar fones e buds" to "添加头戴式耳机和耳塞", "Gerenciar seus aparelhos" to "管理设备",
            "Nenhum fone QCY pareado encontrado." to "未找到已配对的 QCY 耳机。", "Selecione um aparelho QCY pareado para gerenciar." to "选择已配对的 QCY 设备进行管理。",
            "Toque para conectar e controlar" to "轻触以连接和控制", "Intensidade do ANC" to "降噪强度", "Baixa" to "低", "Média" to "中", "Alta" to "高",
            "Seu QCY H3 está pronto" to "QCY H3 已准备就绪", "Veja o que você pode personalizar no SonicFlow." to "查看可在 SonicFlow 中自定义的功能。",
            "Escolha ANC, transparência ou modo adaptativo." to "选择降噪、通透或自适应模式。", "Ajuste o som ao seu gosto." to "按喜好调整音效。",
            "Personalize os controles físicos do H3." to "自定义 H3 的实体按键。", "Configurar" to "设置", "Continuar" to "继续",
            "Emparelhado e pronto para conectar." to "已配对，可以连接。", "Imagem do QCY H3" to "QCY H3 图片"
        ),
        "ko" to mapOf(
            "Mais opções" to "더보기", "Adicionar fones e buds" to "헤드폰 및 이어버드 추가", "Gerenciar seus aparelhos" to "기기 관리",
            "Nenhum fone QCY pareado encontrado." to "페어링된 QCY 헤드폰이 없습니다.", "Selecione um aparelho QCY pareado para gerenciar." to "관리할 페어링된 QCY 기기를 선택하세요.",
            "Toque para conectar e controlar" to "연결 및 제어하려면 탭하세요", "Intensidade do ANC" to "ANC 강도", "Baixa" to "낮음", "Média" to "중간", "Alta" to "높음",
            "Seu QCY H3 está pronto" to "QCY H3를 사용할 수 있습니다", "Veja o que você pode personalizar no SonicFlow." to "SonicFlow에서 설정할 수 있는 기능을 확인하세요.",
            "Escolha ANC, transparência ou modo adaptativo." to "ANC, 주변음 허용 또는 적응형 모드를 선택하세요.", "Ajuste o som ao seu gosto." to "원하는 대로 사운드를 조정하세요.",
            "Personalize os controles físicos do H3." to "H3의 물리 버튼을 설정하세요.", "Configurar" to "설정", "Continuar" to "계속",
            "Emparelhado e pronto para conectar." to "페어링되어 연결할 수 있습니다.", "Imagem do QCY H3" to "QCY H3 이미지"
        ),
        "ja" to mapOf(
            "Mais opções" to "その他のオプション", "Adicionar fones e buds" to "ヘッドホン・イヤホンを追加", "Gerenciar seus aparelhos" to "デバイスを管理",
            "Nenhum fone QCY pareado encontrado." to "ペア設定済みのQCYヘッドホンがありません。", "Selecione um aparelho QCY pareado para gerenciar." to "管理するペア設定済みQCYデバイスを選択してください。",
            "Toque para conectar e controlar" to "タップして接続・操作", "Intensidade do ANC" to "ANCの強さ", "Baixa" to "弱", "Média" to "中", "Alta" to "強",
            "Seu QCY H3 está pronto" to "QCY H3を使用できます", "Veja o que você pode personalizar no SonicFlow." to "SonicFlowで設定できる機能を確認しましょう。",
            "Escolha ANC, transparência ou modo adaptativo." to "ANC、外音取り込み、適応モードを選択できます。", "Ajuste o som ao seu gosto." to "好みに合わせて音を調整できます。",
            "Personalize os controles físicos do H3." to "H3の物理ボタンをカスタマイズできます。", "Configurar" to "設定", "Continuar" to "続行",
            "Emparelhado e pronto para conectar." to "ペア設定済み。接続できます。", "Imagem do QCY H3" to "QCY H3の画像"
        ),
        "ru" to mapOf(
            "Mais opções" to "Другие параметры", "Adicionar fones e buds" to "Добавить наушники и вкладыши", "Gerenciar seus aparelhos" to "Управление устройствами",
            "Nenhum fone QCY pareado encontrado." to "Сопряжённые наушники QCY не найдены.", "Selecione um aparelho QCY pareado para gerenciar." to "Выберите сопряжённое устройство QCY для управления.",
            "Toque para conectar e controlar" to "Нажмите, чтобы подключить и управлять", "Intensidade do ANC" to "Интенсивность ANC", "Baixa" to "Низкая", "Média" to "Средняя", "Alta" to "Высокая",
            "Seu QCY H3 está pronto" to "QCY H3 готов", "Veja o que você pode personalizar no SonicFlow." to "Посмотрите, что можно настроить в SonicFlow.",
            "Escolha ANC, transparência ou modo adaptativo." to "Выберите ANC, прозрачность или адаптивный режим.", "Ajuste o som ao seu gosto." to "Настройте звук по своему вкусу.",
            "Personalize os controles físicos do H3." to "Настройте физические кнопки H3.", "Configurar" to "Настроить", "Continuar" to "Продолжить",
            "Emparelhado e pronto para conectar." to "Сопряжено и готово к подключению.", "Imagem do QCY H3" to "Изображение QCY H3"
        ),
        "af" to mapOf(
            "Mais opções" to "Meer opsies", "Adicionar fones e buds" to "Voeg oorfone en oordopjes by", "Gerenciar seus aparelhos" to "Bestuur jou toestelle",
            "Nenhum fone QCY pareado encontrado." to "Geen gekoppelde QCY-oorfone gevind nie.", "Selecione um aparelho QCY pareado para gerenciar." to "Kies 'n gekoppelde QCY-toestel om te bestuur.",
            "Toque para conectar e controlar" to "Tik om te koppel en te beheer", "Intensidade do ANC" to "ANC-intensiteit", "Baixa" to "Laag", "Média" to "Medium", "Alta" to "Hoog",
            "Seu QCY H3 está pronto" to "Jou QCY H3 is gereed", "Veja o que você pode personalizar no SonicFlow." to "Kyk wat jy in SonicFlow kan aanpas.",
            "Escolha ANC, transparência ou modo adaptativo." to "Kies ANC, deursigtigheid of aanpasbare modus.", "Ajuste o som ao seu gosto." to "Pas die klank na jou smaak aan.",
            "Personalize os controles físicos do H3." to "Pas die H3 se fisiese knoppies aan.", "Configurar" to "Stel op", "Continuar" to "Gaan voort",
            "Emparelhado e pronto para conectar." to "Gepa paar en gereed om te koppel.", "Imagem do QCY H3" to "QCY H3-beeld"
        ),
        "kea" to mapOf(
            "Mais opções" to "Mas opson", "Adicionar fones e buds" to "Adisiona fones y earbuds", "Gerenciar seus aparelhos" to "Jere aparelhu bu",
            "Nenhum fone QCY pareado encontrado." to "N ka atxa fones QCY pareadu.", "Selecione um aparelho QCY pareado para gerenciar." to "Skodje un aparelhu QCY pareadu pa jere-l.",
            "Toque para conectar e controlar" to "Toka pa liga y kontrola", "Intensidade do ANC" to "Forsa di ANC", "Baixa" to "Fraku", "Média" to "Meiu", "Alta" to "Forti",
            "Seu QCY H3 está pronto" to "Bu QCY H3 sta prontu", "Veja o que você pode personalizar no SonicFlow." to "Odja kusas ki bu pode personaliza na SonicFlow.",
            "Escolha ANC, transparência ou modo adaptativo." to "Skodje ANC, transparénsia ô modu adaptativu.", "Ajuste o som ao seu gosto." to "Ajusta som pa bu gostu.",
            "Personalize os controles físicos do H3." to "Personaliza kontrolis fisiku di H3.", "Configurar" to "Konfigura", "Continuar" to "Kontinua",
            "Emparelhado e pronto para conectar." to "Pareadu y prontu pa liga.", "Imagem do QCY H3" to "Imagem di QCY H3"
        ),
        "kmb" to mapOf(
            "Mais opções" to "Mavinga", "Adicionar fones e buds" to "Kukwata mafoni ne buds", "Gerenciar seus aparelhos" to "Kusadila makuami",
            "Nenhum fone QCY pareado encontrado." to "Mafoni QCY akwatilile kima mona.", "Selecione um aparelho QCY pareado para gerenciar." to "Sola kifoni QCY kyakwatilile pa kusadila.",
            "Toque para conectar e controlar" to "Tota pa kukwata ne kutambula", "Intensidade do ANC" to "Kusukula kwavulu ANC", "Baixa" to "Kisoko", "Média" to "Kati", "Alta" to "Kingi",
            "Seu QCY H3 está pronto" to "QCY H3 yaku kuvangula", "Veja o que você pode personalizar no SonicFlow." to "Mona kiki kyoso ukutambula mu SonicFlow.",
            "Escolha ANC, transparência ou modo adaptativo." to "Sola ANC, kumona mu kilu, nenge adapta.", "Ajuste o som ao seu gosto." to "Tumbula som ku mutima waku.",
            "Personalize os controles físicos do H3." to "Tumbula makuami a H3.", "Configurar" to "Kusadila", "Continuar" to "Kusukila",
            "Emparelhado e pronto para conectar." to "Kyakwatilile ne kyaku kukwata.", "Imagem do QCY H3" to "Kifwanikisu kya QCY H3"
        )
    )
    private val visualStyleTranslations = mapOf(
        "en" to mapOf(
            "Estilo visual" to "Visual style", "Escolha ou combine a linguagem visual" to "Choose or blend visual styles",
            "One UI 9.5 híbrido" to "One UI 9.5 hybrid", "ColorOS 17 híbrido" to "ColorOS 17 hybrid", "Misturar" to "Blend",
            "Mais One UI" to "More One UI", "Mais ColorOS" to "More ColorOS"
        ),
        "zh" to mapOf(
            "Estilo visual" to "视觉风格", "Escolha ou combine a linguagem visual" to "选择或混合视觉风格",
            "One UI 9.5 híbrido" to "One UI 9.5 混合风格", "ColorOS 17 híbrido" to "ColorOS 17 混合风格", "Misturar" to "混合",
            "Mais One UI" to "偏向 One UI", "Mais ColorOS" to "偏向 ColorOS"
        ),
        "ko" to mapOf(
            "Estilo visual" to "시각 스타일", "Escolha ou combine a linguagem visual" to "시각 스타일을 선택하거나 조합하세요",
            "One UI 9.5 híbrido" to "One UI 9.5 하이브리드", "ColorOS 17 híbrido" to "ColorOS 17 하이브리드", "Misturar" to "혼합",
            "Mais One UI" to "One UI에 더 가깝게", "Mais ColorOS" to "ColorOS에 더 가깝게"
        ),
        "ja" to mapOf(
            "Estilo visual" to "ビジュアルスタイル", "Escolha ou combine a linguagem visual" to "スタイルを選択または組み合わせます",
            "One UI 9.5 híbrido" to "One UI 9.5 ハイブリッド", "ColorOS 17 híbrido" to "ColorOS 17 ハイブリッド", "Misturar" to "ミックス",
            "Mais One UI" to "One UI 寄り", "Mais ColorOS" to "ColorOS 寄り"
        ),
        "ru" to mapOf(
            "Estilo visual" to "Визуальный стиль", "Escolha ou combine a linguagem visual" to "Выберите или смешайте визуальные стили",
            "One UI 9.5 híbrido" to "Гибрид One UI 9.5", "ColorOS 17 híbrido" to "Гибрид ColorOS 17", "Misturar" to "Смешать",
            "Mais One UI" to "Больше One UI", "Mais ColorOS" to "Больше ColorOS"
        ),
        "af" to mapOf(
            "Estilo visual" to "Visuele styl", "Escolha ou combine a linguagem visual" to "Kies of meng visuele style",
            "One UI 9.5 híbrido" to "One UI 9.5-baster", "ColorOS 17 híbrido" to "ColorOS 17-baster", "Misturar" to "Meng",
            "Mais One UI" to "Meer One UI", "Mais ColorOS" to "Meer ColorOS"
        ),
        "kea" to mapOf(
            "Estilo visual" to "Stilu vizual", "Escolha ou combine a linguagem visual" to "Skodje ô misturá stilu vizual",
            "One UI 9.5 híbrido" to "One UI 9.5 misturadu", "ColorOS 17 híbrido" to "ColorOS 17 misturadu", "Misturar" to "Misturá",
            "Mais One UI" to "Mas One UI", "Mais ColorOS" to "Mas ColorOS"
        ),
        "kmb" to mapOf(
            "Estilo visual" to "Mafuti a mona", "Escolha ou combine a linguagem visual" to "Sola nange koleta mafuti a mona",
            "One UI 9.5 híbrido" to "One UI 9.5 ya kuvanga", "ColorOS 17 híbrido" to "ColorOS 17 ya kuvanga", "Misturar" to "Vanga",
            "Mais One UI" to "One UI mingi", "Mais ColorOS" to "ColorOS mingi"
        )
    )
    private val uiTranslations = mapOf(
        "en" to mapOf("Fechar" to "Close", "Nome dos fones" to "Headphone name", "Este nome aparece em todo o SonicFlow." to "This name appears throughout SonicFlow."),
        "zh" to mapOf("Fechar" to "关闭", "Nome dos fones" to "耳机名称", "Este nome aparece em todo o SonicFlow." to "此名称会显示在 SonicFlow 的各处。"),
        "ko" to mapOf("Fechar" to "닫기", "Nome dos fones" to "헤드폰 이름", "Este nome aparece em todo o SonicFlow." to "이 이름은 SonicFlow 전체에 표시됩니다."),
        "ja" to mapOf("Fechar" to "閉じる", "Nome dos fones" to "ヘッドホン名", "Este nome aparece em todo o SonicFlow." to "この名前は SonicFlow 全体に表示されます。"),
        "ru" to mapOf("Fechar" to "Закрыть", "Nome dos fones" to "Имя наушников", "Este nome aparece em todo o SonicFlow." to "Это имя отображается во всём SonicFlow."),
        "af" to mapOf("Fechar" to "Sluit", "Nome dos fones" to "Oorfone se naam", "Este nome aparece em todo o SonicFlow." to "Hierdie naam verskyn oral in SonicFlow."),
        "kea" to mapOf("Fechar" to "Serra", "Nome dos fones" to "Nomi di fones", "Este nome aparece em todo o SonicFlow." to "Es nomi ta parse na tudu SonicFlow."),
        "kmb" to mapOf("Fechar" to "Funga", "Nome dos fones" to "Dijina ya mafoni", "Este nome aparece em todo o SonicFlow." to "Dijina eyi imoneka mu SonicFlow yoso.")
    )
    private val additionalTranslations = mapOf("en" to mapOf(
        "Sobre mim" to "About me", "Minhas redes sociais" to "My social media",
        "Ajude a investir neste e em novos projetos" to "Help fund this and future projects",
        "Toque nos dados para copiá-los." to "Tap a detail to copy it.",
        "PIX • Brasil" to "PIX • Brazil", "IBAN • Europa" to "IBAN • Europe",
        "SWIFT • Estados Unidos" to "SWIFT • United States", "Ajustar áudio" to "Modify audio settings",
        "Acesso à internet e serviço em segundo plano" to "Internet and background service access",
        "Desconectado" to "Disconnected", "Live notifications" to "Live notifications",
        "Controles ANC na Now Bar enquanto o fone estiver conectado" to "ANC controls in the Now Bar while the headphones are connected",
        "Adaptar ao Material You" to "Match Material You", "Usar a cor dinâmica do sistema na Now Bar" to "Use the system dynamic color in the Now Bar",
        "Conectado" to "Connected", "Fone conectado" to "Headphones connected", "Cena ANC" to "ANC mode",
        "Intensidade" to "Strength", "Redução de ruído" to "Noise reduction", "Deslocamento" to "Commute",
        "Ambiente interno" to "Indoor", "Redução de vento" to "Wind reduction", "Adaptativo" to "Adaptive",
        "System language" to "System language", "Portuguese (Brazil)" to "Portuguese (Brazil)",
        "Portuguese (Angola)" to "Portuguese (Angola)", "Portuguese (Cape Verde)" to "Portuguese (Cape Verde)",
        "Portuguese (Mozambique)" to "Portuguese (Mozambique)", "Cape Verdean Creole" to "Cape Verdean Creole",
        "English" to "English", "Kimbundu" to "Kimbundu", "Fone conectado. Cancelamento de ruído" to "Headphones connected. Noise cancellation",
        "Fone conectado" to "Headphones connected", "Pop-up" to "Pop-up", "Ajuste o som" to "Tune your sound",
        "Cena ANC" to "ANC mode", "Intensidade" to "Strength", "Redução de ruído" to "Noise reduction",
        "Deslocamento" to "Commute", "Ambiente interno" to "Indoor", "Redução de vento" to "Wind reduction", "Adaptativo" to "Adaptive",
        "Perfis de som" to "Sound profiles", "O sistema não disponibilizou bandas de equalização." to "The system did not provide equalizer bands.",
        "Equalizador indisponível neste aparelho" to "Equalizer unavailable on this device",
        "Neutro" to "Neutral", "Graves" to "Bass", "Voz" to "Voice", "Clássico" to "Classical", "Agudos" to "Treble",
        "Os ajustes ficam salvos neste aparelho e aplicados ao áudio do sistema enquanto o SonicFlow estiver aberto." to "Settings are saved on this device and applied to system audio while SonicFlow is open.",
        "QCY H3 branco em vista 3D" to "White QCY H3 headphones in 3D view",
        "Permissão de conexão Bluetooth necessária" to "Bluetooth connection permission required",
        "Permissão Bluetooth necessária" to "Bluetooth permission required", "Bluetooth indisponível" to "Bluetooth unavailable",
        "Pronto para conectar" to "Ready to connect", "Desconectado" to "Disconnected", "QCY H3 desconectado" to "QCY H3 disconnected",
        "Não foi possível abrir os serviços Bluetooth do fone" to "Could not open the headphone Bluetooth services",
        "Protocolo do dispositivo não reconhecido" to "Unrecognized device protocol", "Canal de comandos QCY ausente" to "QCY command channel missing",
        "Não foi possível ativar as notificações BLE do fone" to "Could not enable headphone BLE notifications",
        "O fone recusou a ativação das notificações BLE" to "The headphones rejected BLE notifications",
        "Não foi possível ativar as respostas do fone" to "Could not enable headphone responses",
        "O QCY H3 recusou um comando Bluetooth" to "The QCY H3 rejected a Bluetooth command",
        "O canal BLE recusou um comando" to "The BLE channel rejected a command",
        "Conecte o QCY H3 para alterar o ANC" to "Connect the QCY H3 to change ANC",
        "Conecte o QCY H3 para alterar o Modo Gamer" to "Connect the QCY H3 to change Game Mode",
        "Comando do Modo Gamer enviado" to "Game Mode command sent",
        "O canal de comandos do QCY H3 não aceita escrita" to "The QCY H3 command channel does not support writing"
    ),
    "zh" to mapOf(
        "Ajustar áudio" to "调整音频", "Nome no pop-up" to "弹窗名称", "Deixe vazio para usar o nome salvo no Bluetooth." to "留空以使用蓝牙设备名称。", "Nome exibido" to "显示名称", "Concedida" to "已允许", "Não concedida" to "未允许", "Bluetooth e dispositivos próximos" to "蓝牙和附近设备", "Notificações" to "通知", "Sobre outros apps" to "显示在其他应用上层", "Meus fones" to "我的耳机", "Buscando" to "搜索中", "Desconectado" to "已断开连接", "Reconectar" to "重新连接", "Conecte o fone para enviar comandos ANC." to "连接耳机以发送降噪指令。", "Os modos são enviados diretamente pelo Bluetooth LE." to "模式通过蓝牙 LE 直接发送。", "Pop-up" to "弹窗", "Modo Gamer" to "游戏模式", "Reduz a latência do áudio" to "降低音频延迟", "Ativar automaticamente ao abrir um jogo" to "打开游戏时自动启用", "Requer acesso aos dados de uso" to "需要使用情况访问权限", "Sobre mim" to "关于我", "Minhas redes sociais" to "我的社交媒体", "Live notifications" to "实时通知", "Controles ANC na Now Bar enquanto o fone estiver conectado" to "耳机连接时在 Now Bar 中控制降噪", "Adaptar ao Material You" to "匹配 Material You", "Usar a cor dinâmica do sistema na Now Bar" to "在 Now Bar 中使用系统动态颜色", "Conectado" to "已连接", "Fone conectado" to "耳机已连接", "Cena ANC" to "降噪模式", "Intensidade" to "强度", "Redução de ruído" to "降噪", "Deslocamento" to "通勤", "Ambiente interno" to "室内", "Redução de vento" to "抗风噪", "Adaptativo" to "自适应", "System language" to "系统语言", "Portuguese (Brazil)" to "葡萄牙语（巴西）", "Portuguese (Angola)" to "葡萄牙语（安哥拉）", "Portuguese (Cape Verde)" to "葡萄牙语（佛得角）", "Portuguese (Mozambique)" to "葡萄牙语（莫桑比克）", "Cape Verdean Creole" to "佛得角克里奥尔语", "English" to "英语", "Kimbundu" to "金本杜语"
    ),
    "ko" to mapOf(
        "Ajustar áudio" to "오디오 설정", "Nome no pop-up" to "팝업 이름", "Deixe vazio para usar o nome salvo no Bluetooth." to "비워 두면 Bluetooth에 저장된 이름을 사용합니다.", "Nome exibido" to "표시 이름", "Concedida" to "허용됨", "Não concedida" to "허용되지 않음", "Bluetooth e dispositivos próximos" to "Bluetooth 및 주변 기기", "Notificações" to "알림", "Sobre outros apps" to "다른 앱 위에 표시", "Meus fones" to "내 헤드폰", "Buscando" to "검색 중", "Desconectado" to "연결 끊김", "Reconectar" to "다시 연결", "Conecte o fone para enviar comandos ANC." to "ANC 명령을 보내려면 헤드폰을 연결하세요.", "Os modos são enviados diretamente pelo Bluetooth LE." to "모드는 Bluetooth LE를 통해 직접 전송됩니다.", "Pop-up" to "팝업", "Modo Gamer" to "게임 모드", "Reduz a latência do áudio" to "오디오 지연 시간 감소", "Ativar automaticamente ao abrir um jogo" to "게임을 열면 자동으로 켜기", "Requer acesso aos dados de uso" to "사용 정보 액세스가 필요합니다", "Sobre mim" to "내 정보", "Minhas redes sociais" to "내 소셜 미디어", "Live notifications" to "실시간 알림", "Controles ANC na Now Bar enquanto o fone estiver conectado" to "헤드폰 연결 중 Now Bar에서 ANC 제어", "Adaptar ao Material You" to "Material You 색상 사용", "Usar a cor dinâmica do sistema na Now Bar" to "Now Bar에 시스템 동적 색상 사용", "Conectado" to "연결됨", "Fone conectado" to "헤드폰 연결됨", "Cena ANC" to "ANC 모드", "Intensidade" to "강도", "Redução de ruído" to "소음 감소", "Deslocamento" to "이동", "Ambiente interno" to "실내", "Redução de vento" to "바람 소음 감소", "Adaptativo" to "적응형", "System language" to "시스템 언어", "Portuguese (Brazil)" to "포르투갈어(브라질)", "Portuguese (Angola)" to "포르투갈어(앙골라)", "Portuguese (Cape Verde)" to "포르투갈어(카보베르데)", "Portuguese (Mozambique)" to "포르투갈어(모잠비크)", "Cape Verdean Creole" to "카보베르데 크리올어", "English" to "영어", "Kimbundu" to "킴분두어"
    ),
    "ja" to mapOf(
        "Ajustar áudio" to "オーディオ設定", "Nome no pop-up" to "ポップアップ名", "Deixe vazio para usar o nome salvo no Bluetooth." to "空欄の場合はBluetoothの名前を使用します。", "Nome exibido" to "表示名", "Concedida" to "許可済み", "Não concedida" to "未許可", "Bluetooth e dispositivos próximos" to "Bluetoothと付近のデバイス", "Notificações" to "通知", "Sobre outros apps" to "他のアプリの上に表示", "Meus fones" to "ヘッドホン", "Buscando" to "検索中", "Desconectado" to "未接続", "Reconectar" to "再接続", "Conecte o fone para enviar comandos ANC." to "ANCを操作するにはヘッドホンを接続してください。", "Os modos são enviados diretamente pelo Bluetooth LE." to "モードはBluetooth LEで直接送信されます。", "Pop-up" to "ポップアップ", "Modo Gamer" to "ゲームモード", "Reduz a latência do áudio" to "音声遅延を短縮", "Ativar automaticamente ao abrir um jogo" to "ゲーム起動時に自動で有効化", "Requer acesso aos dados de uso" to "使用状況へのアクセスが必要です", "Sobre mim" to "開発者について", "Minhas redes sociais" to "ソーシャルメディア", "Live notifications" to "ライブ通知", "Controles ANC na Now Bar enquanto o fone estiver conectado" to "ヘッドホン接続中にNow BarでANCを操作", "Adaptar ao Material You" to "Material Youに合わせる", "Usar a cor dinâmica do sistema na Now Bar" to "Now Barにシステムの動的カラーを使用", "Conectado" to "接続済み", "Fone conectado" to "ヘッドホン接続済み", "Cena ANC" to "ANCモード", "Intensidade" to "強度", "Redução de ruído" to "ノイズ低減", "Deslocamento" to "移動", "Ambiente interno" to "屋内", "Redução de vento" to "風切り音低減", "Adaptativo" to "自動", "System language" to "システム言語", "Portuguese (Brazil)" to "ポルトガル語（ブラジル）", "Portuguese (Angola)" to "ポルトガル語（アンゴラ）", "Portuguese (Cape Verde)" to "ポルトガル語（カーボベルデ）", "Portuguese (Mozambique)" to "ポルトガル語（モザンビーク）", "Cape Verdean Creole" to "カーボベルデ・クレオール語", "English" to "英語", "Kimbundu" to "キンブンド語"
    ),
    "ru" to mapOf(
        "Ajustar áudio" to "Настройки звука", "Nome no pop-up" to "Имя во всплывающем окне", "Deixe vazio para usar o nome salvo no Bluetooth." to "Оставьте пустым, чтобы использовать имя Bluetooth.", "Nome exibido" to "Отображаемое имя", "Concedida" to "Разрешено", "Não concedida" to "Не разрешено", "Bluetooth e dispositivos próximos" to "Bluetooth и устройства поблизости", "Notificações" to "Уведомления", "Sobre outros apps" to "Поверх других приложений", "Meus fones" to "Мои наушники", "Buscando" to "Поиск", "Desconectado" to "Не подключено", "Reconectar" to "Подключить снова", "Conecte o fone para enviar comandos ANC." to "Подключите наушники для управления ANC.", "Os modos são enviados diretamente pelo Bluetooth LE." to "Режимы передаются напрямую через Bluetooth LE.", "Pop-up" to "Всплывающее окно", "Modo Gamer" to "Игровой режим", "Reduz a latência do áudio" to "Снижает задержку звука", "Ativar automaticamente ao abrir um jogo" to "Включать при запуске игры", "Requer acesso aos dados de uso" to "Требуется доступ к статистике использования", "Sobre mim" to "Обо мне", "Minhas redes sociais" to "Мои соцсети", "Live notifications" to "Текущие уведомления", "Controles ANC na Now Bar enquanto o fone estiver conectado" to "Управление ANC в Now Bar при подключённых наушниках", "Adaptar ao Material You" to "Цвет Material You", "Usar a cor dinâmica do sistema na Now Bar" to "Использовать системный динамический цвет в Now Bar", "Conectado" to "Подключено", "Fone conectado" to "Наушники подключены", "Cena ANC" to "Режим ANC", "Intensidade" to "Интенсивность", "Redução de ruído" to "Шумоподавление", "Deslocamento" to "В дороге", "Ambiente interno" to "В помещении", "Redução de vento" to "Подавление ветра", "Adaptativo" to "Адаптивный", "System language" to "Системный язык", "Portuguese (Brazil)" to "Португальский (Бразилия)", "Portuguese (Angola)" to "Португальский (Ангола)", "Portuguese (Cape Verde)" to "Португальский (Кабо-Верде)", "Portuguese (Mozambique)" to "Португальский (Мозамбик)", "Cape Verdean Creole" to "Креольский Кабо-Верде", "English" to "Английский", "Kimbundu" to "Кимбунду"
    ),
    "af" to mapOf(
        "Live notifications" to "Regstreekse kennisgewings", "Controles ANC na Now Bar enquanto o fone estiver conectado" to "ANC-beheer in die Now Bar terwyl die oorfone gekoppel is", "Adaptar ao Material You" to "Pas by Material You aan", "Usar a cor dinâmica do sistema na Now Bar" to "Gebruik die stelsel se dinamiese kleur in die Now Bar", "Conectado" to "Gekoppel", "Fone conectado" to "Oorfone gekoppel", "Desligado" to "Af", "Transparência" to "Deursigtigheid", "Cancelamento de ruído" to "Geraaskansellasie", "System language" to "Stelseltaal", "Portuguese (Brazil)" to "Portugees (Brasilië)", "Portuguese (Angola)" to "Portugees (Angola)", "Portuguese (Cape Verde)" to "Portugees (Kaap Verde)", "Portuguese (Mozambique)" to "Portugees (Mosambiek)", "Cape Verdean Creole" to "Kaapverdiese Kreools", "English" to "Engels", "Kimbundu" to "Kimbundu"
    ),
    "kea" to mapOf(
        "Live notifications" to "Notifikason en tenpu real", "Controles ANC na Now Bar enquanto o fone estiver conectado" to "Kontrolu ANC na Now Bar kuandu fones sta ligadu", "Adaptar ao Material You" to "Adapta pa Material You", "Usar a cor dinâmica do sistema na Now Bar" to "Uza kor dinamiku di sistema na Now Bar", "Conectado" to "Ligadu", "Fone conectado" to "Fones ligadu", "Desligado" to "Désliga", "Transparência" to "Transparénsia", "Cancelamento de ruído" to "Kanselamentu di barulhu", "System language" to "Língua di sistema", "Portuguese (Brazil)" to "Purtugês (Brasil)", "Portuguese (Angola)" to "Purtugês (Angola)", "Portuguese (Cape Verde)" to "Kriolu", "Portuguese (Mozambique)" to "Purtugês (Moçambiki)", "Cape Verdean Creole" to "Kriolu", "English" to "Inglês", "Kimbundu" to "Kimbundu"
    ),
    "kmb" to mapOf(
        "Live notifications" to "Malongi a kyele", "Controles ANC na Now Bar enquanto o fone estiver conectado" to "Kutambulula ANC mu Now Bar kifoni kyakwatilile", "Adaptar ao Material You" to "Kusoba ku Material You", "Usar a cor dinâmica do sistema na Now Bar" to "Kusadila rangi ya sistema mu Now Bar", "Conectado" to "Kyakwatilile", "Fone conectado" to "Mafoni akwatilile", "Desligado" to "Kufwisa", "Transparência" to "Kumona mu kilu", "Cancelamento de ruído" to "Kusukula kwavulu", "System language" to "Kibekelo kya sistema", "Portuguese (Brazil)" to "Português (Brasil)", "Portuguese (Angola)" to "Português (Angola)", "Portuguese (Cape Verde)" to "Português (Cabo Verde)", "Portuguese (Mozambique)" to "Português (Moçambique)", "Cape Verdean Creole" to "Kriolu", "English" to "Inglês", "Kimbundu" to "Kimbundu"
    ))
    private val translations = mapOf(
        "en" to mapOf("Ajustes" to "Settings", "Sobre" to "About", "Nome no pop-up" to "Pop-up name", "Deixe vazio para usar o nome salvo no Bluetooth." to "Leave empty to use the Bluetooth name.", "Nome exibido" to "Display name", "Permissões" to "Permissions", "Idioma" to "Language", "Escolher idioma" to "Select language", "Idioma do sistema" to "System language", "Concedida" to "Allowed", "Não concedida" to "Not allowed", "Bluetooth e dispositivos próximos" to "Bluetooth and nearby devices", "Notificações" to "Notifications", "Sobre outros apps" to "Display over other apps", "Abrir configurações" to "Open settings", "SonicFlow" to "SonicFlow", "Meus fones" to "My headphones", "Som" to "Sound", "Fones" to "Headphones", "Conectar" to "Connect", "Reconectar" to "Reconnect", "Buscando" to "Searching", "Cancelamento de ruído" to "Noise cancellation", "Desligado" to "Off", "Transparência" to "Transparency", "Equalizador" to "Equalizer", "Ajuste o som" to "Tune your sound", "Pop-up" to "Pop-up", "Card Pop-up" to "Pop-up card", "Aviso ao trocar de dispositivo" to "Device switch alert", "Modo Gamer" to "Game mode", "Reduz a latência do áudio" to "Reduces audio latency", "Ativar automaticamente ao abrir um jogo" to "Turn on automatically when a game opens", "Pronto para conectar" to "Ready to connect", "Conecte o fone para enviar comandos ANC." to "Connect your headphones to send ANC commands.", "Os modos são enviados diretamente pelo Bluetooth LE." to "Modes are sent directly over Bluetooth LE.", "Sobre outros apps • parte inferior" to "Over other apps • bottom", "Toque para permitir sobreposição" to "Tap to allow overlay", "Áudio pausado neste celular" to "Audio paused on this phone", "Áudio retomado neste celular" to "Audio resumed on this phone", "Atualização de firmware" to "Firmware update", "Verificar e atualizar pelo app oficial QCY" to "Check and update with the official QCY app", "O firmware do QCY H3 é distribuído pelo app oficial QCY. Abra-o para verificar e instalar atualizações disponíveis." to "QCY H3 firmware is distributed through the official QCY app. Open it to check for and install available updates.", "Abrir QCY" to "Open QCY", "Cancelar" to "Cancel"),
        "zh" to mapOf("Ajustes" to "设置", "Sobre" to "关于", "Idioma" to "语言", "Escolher idioma" to "选择语言", "Idioma do sistema" to "系统语言", "Permissões" to "权限", "Conectar" to "连接", "Reconectar" to "重新连接", "Cancelamento de ruído" to "降噪", "Desligado" to "关闭", "Transparência" to "通透模式", "Equalizador" to "均衡器", "Fones" to "耳机", "Som" to "声音", "Áudio pausado neste celular" to "音频已在此手机暂停", "Áudio retomado neste celular" to "音频已在此手机恢复"),
        "ko" to mapOf("Ajustes" to "설정", "Sobre" to "정보", "Idioma" to "언어", "Escolher idioma" to "언어 선택", "Idioma do sistema" to "시스템 언어", "Permissões" to "권한", "Conectar" to "연결", "Reconectar" to "다시 연결", "Cancelamento de ruído" to "노이즈 캔슬링", "Desligado" to "끄기", "Transparência" to "주변 소리", "Equalizador" to "이퀄라이저", "Fones" to "헤드폰", "Som" to "사운드", "Áudio pausado neste celular" to "이 휴대전화에서 오디오 일시중지", "Áudio retomado neste celular" to "이 휴대전화에서 오디오 재개"),
        "ja" to mapOf("Ajustes" to "設定", "Sobre" to "アプリ情報", "Idioma" to "言語", "Escolher idioma" to "言語を選択", "Idioma do sistema" to "システム言語", "Permissões" to "権限", "Conectar" to "接続", "Reconectar" to "再接続", "Cancelamento de ruído" to "ノイズキャンセリング", "Desligado" to "オフ", "Transparência" to "外音取り込み", "Equalizador" to "イコライザー", "Fones" to "ヘッドホン", "Som" to "サウンド"),
        "ru" to mapOf("Ajustes" to "Настройки", "Sobre" to "О приложении", "Idioma" to "Язык", "Escolher idioma" to "Выбрать язык", "Idioma do sistema" to "Язык системы", "Permissões" to "Разрешения", "Conectar" to "Подключить", "Reconectar" to "Переподключить", "Cancelamento de ruído" to "Шумоподавление", "Desligado" to "Выкл.", "Transparência" to "Прозрачность", "Equalizador" to "Эквалайзер", "Fones" to "Наушники", "Som" to "Звук"),
        "af" to mapOf("Ajustes" to "Instellings", "Sobre" to "Oor", "Idioma" to "Taal", "Escolher idioma" to "Kies taal", "Idioma do sistema" to "Stelseltaal", "Permissões" to "Toestemmings", "Conectar" to "Koppel", "Reconectar" to "Herkoppel", "Cancelamento de ruído" to "Geraaskansellasie", "Desligado" to "Af", "Transparência" to "Deursigtigheid", "Equalizador" to "Gelykmaker", "Fones" to "Oorfone", "Som" to "Klank"),
        "kea" to mapOf("Ajustes" to "Konfigurason", "Sobre" to "Sobri", "Idioma" to "Língua", "Escolher idioma" to "Skodje língua", "Idioma do sistema" to "Língua di sistema", "Permissões" to "Permison", "Conectar" to "Liga", "Reconectar" to "Liga ôtu bês", "Cancelamento de ruído" to "Kanselamentu di barulhu", "Desligado" to "Désliga", "Transparência" to "Transparénsia", "Equalizador" to "Ikualizador", "Fones" to "Fones", "Som" to "Som"),
        "kmb" to mapOf("Ajustes" to "Mavulu", "Sobre" to "Mu", "Idioma" to "Kibekelo", "Escolher idioma" to "Sola kibekelo", "Idioma do sistema" to "Kibekelo kya sistema", "Permissões" to "Kusoneka", "Conectar" to "Kukwata", "Reconectar" to "Kukwata kasyena", "Cancelamento de ruído" to "Kusukula kwavulu", "Desligado" to "Kufwisa", "Transparência" to "Kumona mu kilu", "Equalizador" to "Kusolola som", "Fones" to "Mafoni", "Som" to "Som")
    )
}
