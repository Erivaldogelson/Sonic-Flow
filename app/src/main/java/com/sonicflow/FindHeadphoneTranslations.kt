package com.sonicflow

/** Portuguese source strings plus English fallback for the Find Headphone feature. */
internal object FindHeadphoneTranslations {
    val requiredStrings = setOf(
        "Encontrar fone", "Mapa e proximidade do QCY H3", "Por perto", "Mapa", "QCY H3 · conectado", "QCY H3 · desconectado",
        "Última localização", "O local é salvo quando o fone desconecta. Ative a localização para registrar a próxima desconexão.",
        "Visto pela última vez há %s", "%d min", "%d h", "Precisão aproximada: %s m", "Local salvo quando o fone desconectou. Não é em tempo real.",
        "Abrir no Maps", "Reconectar", "Apagar localização salva", "Permitir localização", "Muito longe", "Longe", "Perto", "Muito perto",
        "Ande para começar", "Esquentando", "Esfriando", "Ande pelo ambiente e veja se o sinal aumenta.", "O sinal está fraco. Verifique os cômodos próximos.",
        "Você está se aproximando do fone.", "O fone está bem perto.", "Tocar som", "Parar (%d s)", "Tire o fone da orelha antes de tocar. Para sozinho em 30 s.",
        "Vibrar", "Conecte o fone para usar a busca por proximidade.", "Sem sinal RSSI no momento. Aguarde ou reconecte o fone.",
        "Sinal de proximidade: %1\$s, %2\$d dBm", "Abrir mapa da última localização", "Voltar"
    )
    val english = mapOf(
        "Encontrar fone" to "Find headphones", "Mapa e proximidade do QCY H3" to "QCY H3 map and proximity", "Por perto" to "Nearby", "Mapa" to "Map", "QCY H3 · conectado" to "QCY H3 · connected", "QCY H3 · desconectado" to "QCY H3 · disconnected",
        "Última localização" to "Last location", "Sem localização salva" to "No saved location", "O local é salvo quando o fone desconecta. Ative a localização para registrar a próxima desconexão." to "Location is saved when the headphones disconnect. Allow location access to save the next disconnect location.",
        "Visto pela última vez há %s" to "Last seen %s ago", "%d min" to "%d min", "%d h" to "%d hr", "Precisão aproximada: %s m" to "Approximate accuracy: %s m", "Local salvo quando o fone desconectou. Não é em tempo real." to "Location is saved when the headphones disconnect. It is not real time.",
        "Abrir no Maps" to "Open in Maps", "Reconectar" to "Reconnect", "Apagar localização salva" to "Clear saved location", "Localização apagada" to "Location cleared", "Permitir localização" to "Allow location", "Abra as configurações para permitir a localização em segundo plano." to "Open settings to allow background location.",
        "Muito longe" to "Very far", "Longe" to "Far", "Perto" to "Near", "Muito perto" to "Very near", "Ande para começar" to "Move around to start", "Esquentando" to "Getting warmer", "Esfriando" to "Getting colder",
        "Ande pelo ambiente e veja se o sinal aumenta." to "Move around and watch for the signal to improve.", "O sinal está fraco. Verifique os cômodos próximos." to "The signal is weak. Check nearby rooms.", "Você está se aproximando do fone." to "You are getting closer to the headphones.", "O fone está bem perto." to "The headphones are very close.",
        "Tocar som" to "Play sound", "Parar (%d s)" to "Stop (%d s)", "Tire o fone da orelha antes de tocar. Para sozinho em 30 s." to "Take the headphones off before playing sound. It stops automatically after 30 seconds.", "Vibrar" to "Vibrate", "Conecte o fone para usar a busca por proximidade." to "Connect the headphones to use nearby search.", "Sem sinal RSSI no momento. Aguarde ou reconecte o fone." to "No RSSI signal right now. Wait or reconnect the headphones.", "Sinal de proximidade: %1\$s, %2\$d dBm" to "Proximity signal: %1\$s, %2\$dBm",
        "Tela para encontrar o QCY H3 por proximidade ou última localização." to "Find your QCY H3 by proximity or last known location.", "Abrir mapa da última localização" to "Open last known location map", "Voltar" to "Back"
    )
}
