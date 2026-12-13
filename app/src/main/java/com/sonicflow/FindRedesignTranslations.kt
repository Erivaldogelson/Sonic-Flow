package com.sonicflow

/** Updated proximity labels and short hints for the redesigned Nearby screen. */
internal object FindRedesignTranslations {
    val requiredStrings = setOf(
        "Perto", "Muito perto", "Ande para começar",
        "Está chegando mais perto. Olhe ao redor.",
        "Quase lá. Fique aqui por um momento.",
        "Busca pausada enquanto áudio ou microfone estiver em uso. Pause a mídia ou encerre a chamada para localizar o fone."
    )

    val english = mapOf(
        "Perto" to "Close",
        "Muito perto" to "Very close",
        "Ande para começar" to "Walk to start",
        "Está chegando mais perto. Olhe ao redor." to "Getting warmer. Look around.",
        "Quase lá. Fique aqui por um momento." to "Almost there. Stay here a moment.",
        "Busca pausada enquanto áudio ou microfone estiver em uso. Pause a mídia ou encerre a chamada para localizar o fone." to "Nearby search is paused while audio is playing or the microphone is in use. Pause playback or end the call to find your headphones."
    )

    val localized = mapOf(
        "en" to english,
        "zh" to mapOf(
            "Perto" to "较近", "Muito perto" to "非常近", "Ande para começar" to "走动以开始",
            "Está chegando mais perto. Olhe ao redor." to "越来越近了。看看周围。",
            "Quase lá. Fique aqui por um momento." to "快找到了。请在这里稍等。",
            "Busca pausada enquanto áudio ou microfone estiver em uso. Pause a mídia ou encerre a chamada para localizar o fone." to "音频播放或麦克风使用期间，附近搜索已暂停。暂停播放或结束通话后再查找耳机。"
        ),
        "ko" to mapOf(
            "Perto" to "가까움", "Muito perto" to "매우 가까움", "Ande para começar" to "걸어서 시작하세요",
            "Está chegando mais perto. Olhe ao redor." to "점점 가까워지고 있어요. 주변을 살펴보세요.",
            "Quase lá. Fique aqui por um momento." to "거의 다 찾았어요. 잠시 이곳에 머물러 주세요.",
            "Busca pausada enquanto áudio ou microfone estiver em uso. Pause a mídia ou encerre a chamada para localizar o fone." to "오디오가 재생 중이거나 마이크 사용 중에는 주변 검색이 일시 중지됩니다. 재생을 멈추거나 통화를 끝낸 뒤 찾아보세요."
        ),
        "ja" to mapOf(
            "Perto" to "近い", "Muito perto" to "とても近い", "Ande para começar" to "歩いて開始",
            "Está chegando mais perto. Olhe ao redor." to "近づいています。周囲を見てください。",
            "Quase lá. Fique aqui por um momento." to "もうすぐです。しばらくここにいてください。",
            "Busca pausada enquanto áudio ou microfone estiver em uso. Pause a mídia ou encerre a chamada para localizar o fone." to "音声再生中またはマイク使用中は近くの検索を一時停止します。再生を停止するか通話を終了してから探してください。"
        ),
        "ru" to mapOf(
            "Perto" to "Близко", "Muito perto" to "Очень близко", "Ande para começar" to "Идите, чтобы начать",
            "Está chegando mais perto. Olhe ao redor." to "Вы приближаетесь. Осмотритесь вокруг.",
            "Quase lá. Fique aqui por um momento." to "Почти нашли. Останьтесь здесь ненадолго.",
            "Busca pausada enquanto áudio ou microfone estiver em uso. Pause a mídia ou encerre a chamada para localizar o fone." to "Поиск рядом приостановлен, пока воспроизводится звук или используется микрофон. Остановите воспроизведение или завершите вызов."
        ),
        "af" to mapOf(
            "Perto" to "Naby", "Muito perto" to "Baie naby", "Ande para começar" to "Stap om te begin",
            "Está chegando mais perto. Olhe ao redor." to "Jy kom nader. Kyk rondom jou.",
            "Quase lá. Fique aqui por um momento." to "Amper daar. Bly vir ’n oomblik hier.",
            "Busca pausada enquanto áudio ou microfone estiver em uso. Pause a mídia ou encerre a chamada para localizar o fone." to "Nabye soektog is gepouseer terwyl oudio speel of die mikrofoon gebruik word. Pouseer die media of beëindig die oproep om die oorfone te vind."
        ),
        "kea" to mapOf(
            "Perto" to "Pertu", "Muito perto" to "Muitu pertu", "Ande para começar" to "Anda pa kumesa",
            "Está chegando mais perto. Olhe ao redor." to "Bu sta txiga mas pertu. Odja na volta.",
            "Quase lá. Fique aqui por um momento." to "Bu sta kuazi la. Fika li un poku.",
            "Busca pausada enquanto áudio ou microfone estiver em uso. Pause a mídia ou encerre a chamada para localizar o fone." to "Buska di pertu sta para oras ki audio sta toka ô microfone sta na uza. Para audio ô kaba txamada pa atxa fones."
        ),
        "kmb" to mapOf(
            "Perto" to "Pwa kufupi", "Muito perto" to "Pwa kufupi kyavulu", "Ande para começar" to "Enda pa kukwata",
            "Está chegando mais perto. Olhe ao redor." to "Ukwiza kufupi. Tala mu nzila.",
            "Quase lá. Fique aqui por um momento." to "Kima kyakufupi. Kala apa mu kanda.",
            "Busca pausada enquanto áudio ou microfone estiver em uso. Pause a mídia ou encerre a chamada para localizar o fone." to "Kusaka kwapwa wakati ndinga yasana kana microfone yasadila. Yimina ndinga kana manisa kutela pa kusaka mafoni."
        )
    )
}
