using System.Reflection;
using System.Security.Cryptography.X509Certificates;
using Microsoft.Win32;
using Windows.Management.Deployment;

namespace SonicFlowInstaller;

public sealed class Form1 : Form
{
    private readonly RadioButton _portuguese = new() { Text = "Português (Brasil)", Checked = true, AutoSize = true };
    private readonly RadioButton _english = new() { Text = "English", AutoSize = true };
    private readonly Button _install = new() { Text = "Instalar SonicFlow", AutoSize = true, MinimumSize = new Size(150, 42) };
    private readonly Label _status = new() { Text = "Escolha o idioma do app.", AutoSize = false, Height = 42, TextAlign = ContentAlignment.MiddleLeft };
    private readonly Label _heading = new() { Text = "Instalar SonicFlow", Font = new Font("Segoe UI Semibold", 18F), AutoSize = true, Location = new Point(26, 22) };
    private readonly Label _languageLabel = new() { Text = "Idioma do aplicativo", AutoSize = true, Location = new Point(28, 83) };

    public Form1()
    {
        Text = "Instalador do SonicFlow";
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        MinimizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        ClientSize = new Size(410, 265);
        Font = new Font("Segoe UI", 10F);

        var languages = new FlowLayoutPanel
        {
            Location = new Point(28, 111),
            Size = new Size(340, 34),
            FlowDirection = FlowDirection.LeftToRight,
            WrapContents = false
        };
        languages.Controls.AddRange([_portuguese, _english]);
        _english.Margin = new Padding(24, 3, 3, 3);
        _status.Location = new Point(28, 159);
        _status.Width = 354;
        _install.Location = new Point(28, 207);
        _install.Click += Install_Click;
        _english.CheckedChanged += (_, _) => UpdateLanguageLabels();
        Controls.AddRange([_heading, _languageLabel, languages, _status, _install]);
    }

    private async void Install_Click(object? sender, EventArgs e)
    {
        _install.Enabled = false;
        _portuguese.Enabled = _english.Enabled = false;
        try
        {
            _status.Text = "Preparando a instalação…";
            var packagePath = await ExtractResourceAsync("SonicFlow-Windows-x86-arm64.msixbundle");
            var certificatePath = await ExtractResourceAsync("SonicFlow-DevCert.cer");
            var certificate = X509CertificateLoader.LoadCertificateFromFile(certificatePath);
            const string expectedThumbprint = "7E3CA4665274D0143C0A9DF1D1BA56B178EC27C5";
            if (!string.Equals(certificate.Thumbprint, expectedThumbprint, StringComparison.OrdinalIgnoreCase))
                throw new InvalidOperationException("O certificado do instalador não é válido.");

            _status.Text = "Validando o pacote…";
            using (var store = new X509Store(StoreName.TrustedPeople, StoreLocation.CurrentUser))
            {
                store.Open(OpenFlags.ReadWrite);
                if (!store.Certificates.Find(X509FindType.FindByThumbprint, expectedThumbprint, false).OfType<X509Certificate2>().Any())
                    store.Add(certificate);
            }

            using (var key = Registry.CurrentUser.CreateSubKey(@"Software\SonicFlow"))
                key?.SetValue("AppLanguage", _english.Checked ? "en" : "pt-BR", RegistryValueKind.String);

            _status.Text = "Instalando o SonicFlow…";
            var manager = new PackageManager();
            var deployment = manager.AddPackageAsync(new Uri(packagePath), null, DeploymentOptions.ForceApplicationShutdown);
            var result = await deployment.AsTask();
            if (result.ExtendedErrorCode is not null)
                throw new InvalidOperationException($"A instalação não foi concluída: {result.ErrorText}", result.ExtendedErrorCode);

            _status.Text = _english.Checked ? "SonicFlow installed in English." : "SonicFlow instalado em Português (Brasil).";
            _install.Text = _english.Checked ? "Done" : "Concluído";
        }
        catch (Exception ex)
        {
            _status.Text = ex.Message;
            _install.Enabled = true;
        }
    }

    private void UpdateLanguageLabels()
    {
        var english = _english.Checked;
        Text = english ? "SonicFlow Installer" : "Instalador do SonicFlow";
        _heading.Text = english ? "Install SonicFlow" : "Instalar SonicFlow";
        _languageLabel.Text = english ? "App language" : "Idioma do aplicativo";
        _install.Text = english ? "Install SonicFlow" : "Instalar SonicFlow";
        _status.Text = english ? "Choose the app language." : "Escolha o idioma do app.";
    }

    private static async Task<string> ExtractResourceAsync(string fileName)
    {
        var target = Path.Combine(Path.GetTempPath(), "SonicFlowInstaller", fileName);
        Directory.CreateDirectory(Path.GetDirectoryName(target)!);
        await using var destination = File.Create(target);
        await using var source = Assembly.GetExecutingAssembly().GetManifestResourceStream($"SonicFlowInstaller.Resources.{fileName}")
            ?? throw new FileNotFoundException($"Arquivo de instalação ausente: {fileName}");
        await source.CopyToAsync(destination);
        return target;
    }
}
