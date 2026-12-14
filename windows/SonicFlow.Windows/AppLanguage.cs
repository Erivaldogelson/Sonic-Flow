using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Media;
using Microsoft.Win32;
using System.Globalization;
using Windows.Storage;

namespace SonicFlow_Windows;

internal static class AppLanguage
{
    private const string Setting = "AppLanguage";

    private static readonly IReadOnlyDictionary<string, string> English = new Dictionary<string, string>
    {
        ["Meus fones"] = "My headphones", ["Botões"] = "Buttons", ["Personalize os botões do QCY H3"] = "Customize QCY H3 buttons",
        ["Voltar"] = "Back", ["Toque em um botão do QCY H3 para personalizar as ações."] = "Tap a QCY H3 button to customize its actions.",
        ["Multifunção"] = "Multifunction", ["MULTIFUNÇÃO"] = "MULTIFUNCTION", ["Conecte-se ao QCY H3 e ajuste o áudio por Bluetooth."] = "Connect to QCY H3 and adjust audio over Bluetooth.",
        ["Desconectado"] = "Disconnected", ["Conectado"] = "Connected", ["Procurando"] = "Searching", ["DISPOSITIVO"] = "DEVICE",
        ["Pronto para conectar"] = "Ready to connect", ["Bateria do fone"] = "Headphone battery", ["Os dados da bateria aparecem quando o fone se conecta."] = "Battery details appear when the headphones connect.",
        ["Conectar"] = "Connect", ["Conectando…"] = "Connecting…", ["Liberar fone"] = "Release headphones", ["Conectar aqui"] = "Connect here", ["Pausado"] = "Paused",
        ["Cancelamento de ruído"] = "Noise cancellation", ["Escolha como quer ouvir o ambiente."] = "Choose how you want to hear your surroundings.",
        ["Desligado"] = "Off", ["Transparência"] = "Transparency", ["Cena ANC"] = "ANC scene", ["Redução de ruído"] = "Noise reduction",
        ["Deslocamento"] = "Commute", ["Ambiente interno"] = "Indoor", ["Redução de vento"] = "Wind reduction", ["Adaptativo"] = "Adaptive",
        ["Intensidade"] = "Strength", ["Intensidade ANC"] = "ANC intensity", ["Conecte o QCY H3 para enviar os controles ANC."] = "Connect QCY H3 to send ANC controls.",
        ["Modo Gamer"] = "Game mode", ["Ativa o modo de baixa latência do QCY H3."] = "Enables low latency mode on QCY H3.", ["Ativado"] = "On", ["Desativado"] = "Off",
        ["Remapear botões"] = "Remap buttons", ["Escolha o que cada clique dos botões físicos faz."] = "Choose what each physical button press does.",
        ["Volume + • clique"] = "Volume + • click", ["Volume − • clique"] = "Volume − • click", ["Multifunção • 1 clique"] = "Multifunction • 1 click",
        ["Multifunção • 2 cliques"] = "Multifunction • 2 clicks", ["Multifunção • 3 cliques"] = "Multifunction • 3 clicks", ["Multifunção • 4 cliques"] = "Multifunction • 4 clicks",
        ["Aumentar volume"] = "Volume up", ["Diminuir volume"] = "Volume down", ["Próxima faixa"] = "Next track", ["Faixa anterior"] = "Previous track",
        ["Reproduzir / pausar"] = "Play / pause", ["Assistente de voz"] = "Voice assistant", ["Alternar ANC"] = "Toggle ANC", ["Nenhuma ação"] = "No action",
        ["Os comandos são enviados diretamente ao fone pelo protocolo Bluetooth LE do fabricante."] = "Commands are sent directly to the headphones over the manufacturer's Bluetooth LE protocol.",
        ["Abrir SonicFlow"] = "Open SonicFlow", ["Controles de ruído"] = "Noise controls", ["Cancelamento ativo"] = "Noise cancelling", ["Som ambiente"] = "Ambient sound", ["Desconectar"] = "Disconnect",
        ["Localizar fone"] = "Find headphones", ["Toque um som para encontrar o QCY H3."] = "Play a sound to find QCY H3.",
        ["Emparelhar QCY H3"] = "Pair QCY H3", ["Adicionar headphone e buds"] = "Add headphones and earbuds",
        ["Ligue o fone e deixe-o em modo de pareamento. Depois, selecione-o na lista."] = "Turn on the headphones in pairing mode, then select them from the list.",
        ["Fones QCY encontrados"] = "QCY headphones found", ["Procurando fones QCY por Bluetooth LE…"] = "Searching for QCY headphones over Bluetooth LE…",
        ["Selecione o fone QCY que deseja conectar."] = "Select the QCY headphones you want to connect.", ["Toque para emparelhar"] = "Select to pair",
        ["Conectando ao fone…"] = "Connecting to the headphones…", ["Buscar novamente"] = "Search again",
        ["Busca de pareamento cancelada"] = "Pairing search cancelled",
        ["Fones salvos"] = "Saved headphones", ["Apagar fone salvo"] = "Forget saved headphones", ["Apagar"] = "Forget",
        ["Isso remove do SonicFlow as informações de todos os fones QCY salvos. O pareamento do Windows não será removido."] = "This removes saved QCY headphone details from SonicFlow. Windows Bluetooth pairing will remain.",
        ["Nenhum fone QCY encontrado. Verifique o modo de pareamento e tente novamente."] = "No QCY headphones found. Check pairing mode and try again.",
        ["Não foi possível conectar. Tente selecionar o fone novamente."] = "Could not connect. Try selecting the headphones again.", ["encontrado"] = "found",
        ["Tocar som"] = "Play sound", ["Parar som"] = "Stop sound", ["Áudio em reprodução"] = "Audio is playing",
        ["Pause o áudio antes de tocar o som para localizar o fone."] = "Pause audio before playing the sound to find the headphones.", ["Fechar"] = "Close",
        ["Rastreando o fone"] = "Tracking the headphones", ["Rastreando o fone…"] = "Tracking the headphones…", ["Saída do fone indisponível"] = "Headphone output unavailable", ["Erro ao localizar fone"] = "Could not find headphones",
        ["Conecte o fone QCY como saída de áudio do Windows para tocar o som com segurança."] = "Connect the QCY headphones as a Windows audio output to play the sound safely.",
        ["Não foi possível iniciar o som no fone. Verifique a conexão de áudio e tente novamente."] = "Could not start the sound on the headphones. Check the audio connection and try again.",
        ["Reconectar automaticamente"] = "Reconnect automatically", ["Abrir em janela completa"] = "Open in full window", ["Completa"] = "Full", ["Compacta"] = "Compact",
        ["Nome dos fones"] = "Headphone name", ["Configurações"] = "Settings", ["Aplicar"] = "Apply", ["Cancelar"] = "Cancel", ["Idioma do app"] = "App language",
        ["Preferências"] = "Preferences",
        ["A janela compacta mantém todos os controles em uma coluna rolável. A janela completa organiza os cartões em duas colunas."] = "The compact window keeps controls in one scrollable column. The full window arranges cards in two columns.",
        ["Salvar"] = "Save", ["clique"] = "click", ["cliques"] = "clicks", ["carregando"] = "charging", ["Bateria"] = "Battery", ["O fone está carregando."] = "Headphones are charging.", ["Nível informado pelo QCY H3."] = "Level reported by QCY H3.",
        ["Conecte o fone para enviar os controles ANC."] = "Connect the headphones to send ANC controls.", ["Os modos são enviados diretamente pelo Bluetooth LE."] = "Modes are sent directly over Bluetooth LE.",
        ["Fone liberado para outro aparelho"] = "Headphones released for another device", ["Reconexão automática desativada"] = "Automatic reconnection is off"
    };

    private static readonly IReadOnlyDictionary<string, string> Portuguese = English
        .GroupBy(pair => pair.Value, StringComparer.Ordinal)
        .ToDictionary(group => group.Key, group => group.First().Key, StringComparer.Ordinal);

    public static string Current
    {
        get
        {
            string? value = null;
            try { value = Registry.CurrentUser.OpenSubKey(@"Software\SonicFlow")?.GetValue(Setting) as string; } catch { }
            value ??= ApplicationData.Current.LocalSettings.Values[Setting] as string;
            value ??= CultureInfo.CurrentUICulture.TwoLetterISOLanguageName == "en" ? "en" : "pt-BR";
            return value.StartsWith("en", StringComparison.OrdinalIgnoreCase) ? "en" : "pt-BR";
        }
    }

    public static void Set(string language)
    {
        var selected = language.StartsWith("en", StringComparison.OrdinalIgnoreCase) ? "en" : "pt-BR";
        ApplicationData.Current.LocalSettings.Values[Setting] = selected;
        try
        {
            using var key = Registry.CurrentUser.CreateSubKey(@"Software\SonicFlow");
            key?.SetValue(Setting, selected, RegistryValueKind.String);
        }
        catch { }
    }

    public static string Text(string value) => Current == "en"
        ? English.GetValueOrDefault(value, value)
        : Portuguese.GetValueOrDefault(value, value);

    public static void Apply(DependencyObject root)
    {
        var pending = new Stack<DependencyObject>();
        pending.Push(root);
        while (pending.Count > 0)
        {
            var element = pending.Pop();
            if (element is TextBlock text) text.Text = Text(text.Text);
            if (element is ContentControl content && content.Content is string value) content.Content = Text(value);
            if (element is ToggleSwitch toggle)
            {
                if (toggle.Header is string toggleHeader) toggle.Header = Text(toggleHeader);
                if (toggle.OnContent is string onContent) toggle.OnContent = Text(onContent);
                if (toggle.OffContent is string offContent) toggle.OffContent = Text(offContent);
            }
            if (element is TextBox box && box.Header is string textHeader) box.Header = Text(textHeader);
            for (var i = 0; i < VisualTreeHelper.GetChildrenCount(element); i++) pending.Push(VisualTreeHelper.GetChild(element, i));
        }
    }
}
