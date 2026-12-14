using System.Reflection;
using System.Security.Cryptography.X509Certificates;
using System.Drawing.Drawing2D;
using System.Diagnostics;
using Microsoft.Win32;
using Windows.Management.Deployment;

namespace SonicFlowInstaller;

public sealed class Form1 : Form
{
    private static readonly Version BundledAppVersion = new(2, 0, 59, 0);
    private const string PackageName = "ErivaldoGelson.SonicFlow";
    private const string PackagePublisher = "CN=Erivaldo Gelson da Rocha Joao";
    private readonly RadioButton _portuguese = new() { Text = "Português (Brasil)", Checked = true, AutoSize = true };
    private readonly RadioButton _english = new() { Text = "English", AutoSize = true };
    private readonly RoundedActionButton _install = new() { Text = "Instalar SonicFlow", Size = new Size(240, 50), Location = new Point(32, 330), Anchor = AnchorStyles.Left | AnchorStyles.Bottom };
    private readonly ProgressBar _progress = new() { Location = new Point(36, 316), Size = new Size(520, 8), Anchor = AnchorStyles.Left | AnchorStyles.Right | AnchorStyles.Bottom, Minimum = 0, Maximum = 100, Style = ProgressBarStyle.Continuous };
    private readonly Label _status = new() { Text = "Escolha o idioma do app.", AutoSize = false, Height = 58, TextAlign = ContentAlignment.MiddleLeft, Location = new Point(36, 254), Width = 520, Anchor = AnchorStyles.Left | AnchorStyles.Right | AnchorStyles.Bottom };
    private readonly Label _heading = new() { Text = "Instalar SonicFlow", Font = new Font("Segoe UI", 24F, FontStyle.Bold), AutoSize = true, Location = new Point(32, 26) };
    private readonly Label _description = new() { Text = "Instale o SonicFlow para controlar seus fones QCY no Windows.", AutoSize = false, Height = 46, Location = new Point(36, 82), Width = 520, Font = new Font("Segoe UI", 11F), Anchor = AnchorStyles.Top | AnchorStyles.Left | AnchorStyles.Right };
    private readonly Label _languageLabel = new() { Text = "Idioma do aplicativo", AutoSize = true, Location = new Point(36, 148), Font = new Font("Segoe UI", 11F, FontStyle.Bold) };

    public Form1()
    {
        Text = "Instalador do SonicFlow";
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        MinimizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        ClientSize = new Size(600, 410);
        MinimumSize = new Size(600, 410);
        Font = new Font("Segoe UI", 11F);

        var languages = new FlowLayoutPanel
        {
            Location = new Point(36, 181),
            Size = new Size(520, 48),
            FlowDirection = FlowDirection.LeftToRight,
            WrapContents = false
        };
        languages.Anchor = AnchorStyles.Top | AnchorStyles.Left | AnchorStyles.Right;
        languages.BackColor = BackColor;
        languages.Font = new Font("Segoe UI", 11F);
        languages.Controls.AddRange([_portuguese, _english]);
        _portuguese.Margin = new Padding(0, 8, 3, 3);
        _english.Margin = new Padding(36, 8, 3, 3);
        _install.Click += Install_Click;
        _english.CheckedChanged += (_, _) => UpdateLanguageLabels();
        Controls.AddRange([_heading, _description, _languageLabel, languages, _status, _progress, _install]);
        SystemEvents.UserPreferenceChanged += OnUserPreferenceChanged;
        FormClosed += (_, _) => SystemEvents.UserPreferenceChanged -= OnUserPreferenceChanged;
        ApplySystemTheme();
    }

    private async void Install_Click(object? sender, EventArgs e)
    {
        _install.Enabled = false;
        _portuguese.Enabled = _english.Enabled = false;
        var extractionDirectory = Path.Combine(Path.GetTempPath(), "SonicFlowInstaller", Guid.NewGuid().ToString("N"));
        var stage = "preparar os arquivos";
        try
        {
            SaveLanguagePreference();
            var installedVersion = FindInstalledPackageVersion();
            if (installedVersion is not null && installedVersion >= BundledAppVersion)
            {
                _progress.Value = 100;
                _status.Text = installedVersion == BundledAppVersion
                    ? TextForLanguage("O SonicFlow já está instalado e atualizado.", "SonicFlow is already up to date.")
                    : TextForLanguage($"A versão {installedVersion} do SonicFlow já é mais recente.", $"SonicFlow {installedVersion} is already newer.");
                _install.Text = TextForLanguage("Concluído", "Done");
                return;
            }

            _status.Text = "Preparando a instalação…";
            _progress.Value = 0;
            var packagePath = await GetCachedPackageAsync("SonicFlow-Windows-x86-arm64.msixbundle");
            var certificatePath = await ExtractResourceAsync(extractionDirectory, "SonicFlow-DevCert.cer");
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

            stage = "fechar a versão anterior do SonicFlow";
            _status.Text = TextForLanguage("Fechando o SonicFlow para atualizar…", "Closing SonicFlow to update…");
            await StopRunningAppAsync();

            stage = "instalar o pacote do SonicFlow";
            _status.Text = TextForLanguage("Instalando o SonicFlow…", "Installing SonicFlow…");
            var manager = new PackageManager();
            var deployment = manager.AddPackageAsync(new Uri(packagePath), null, DeploymentOptions.ForceApplicationShutdown);
            var result = await AwaitDeploymentAsync(deployment, percentage => UpdateDeploymentProgress(percentage));
            if (result.ExtendedErrorCode is not null)
                throw new InvalidOperationException($"A instalação não foi concluída: {result.ErrorText}", result.ExtendedErrorCode);

            _progress.Value = 100;
            _status.Text = _english.Checked ? "SonicFlow installed in English." : "SonicFlow instalado em Português (Brasil).";
            _install.Text = _english.Checked ? "Done" : "Concluído";
        }
        catch (Exception ex)
        {
            _status.Text = $"Falha ao {stage}: {ex.Message}";
            _progress.Value = 0;
            _install.Enabled = true;
            _portuguese.Enabled = _english.Enabled = true;
            WriteInstallerLog(stage, ex);
        }
        finally
        {
            try { if (Directory.Exists(extractionDirectory)) Directory.Delete(extractionDirectory, recursive: true); }
            catch (IOException) { }
            catch (UnauthorizedAccessException) { }
        }
    }

    private void SaveLanguagePreference()
    {
        using var key = Registry.CurrentUser.CreateSubKey(@"Software\SonicFlow");
        key?.SetValue("AppLanguage", _english.Checked ? "en" : "pt-BR", RegistryValueKind.String);
    }

    private Version? FindInstalledPackageVersion()
    {
        try
        {
            var package = new PackageManager()
                .FindPackagesForUser(string.Empty, PackageName, PackagePublisher)
                .OrderByDescending(item => item.Id.Version.Major)
                .ThenByDescending(item => item.Id.Version.Minor)
                .ThenByDescending(item => item.Id.Version.Build)
                .ThenByDescending(item => item.Id.Version.Revision)
                .FirstOrDefault();
            if (package is null) return null;
            var version = package.Id.Version;
            return new Version((int)version.Major, (int)version.Minor, (int)version.Build, (int)version.Revision);
        }
        catch
        {
            // If Windows prevents package enumeration, continue with the normal update attempt.
            return null;
        }
    }

    private async Task<string> GetCachedPackageAsync(string fileName)
    {
        var cacheDirectory = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
            "SonicFlow", "InstallerCache");
        Directory.CreateDirectory(cacheDirectory);
        var target = Path.Combine(cacheDirectory, $"{BundledAppVersion}-{fileName}");
        await using var resource = Assembly.GetExecutingAssembly()
            .GetManifestResourceStream($"SonicFlowInstaller.Resources.{fileName}")
            ?? throw new FileNotFoundException($"Arquivo de instalação ausente: {fileName}");

        if (File.Exists(target) && new FileInfo(target).Length == resource.Length)
            return target;

        var temporary = $"{target}.{Guid.NewGuid():N}.partial";
        try
        {
            await using (var destination = new FileStream(temporary, FileMode.CreateNew, FileAccess.Write, FileShare.None))
                await resource.CopyToAsync(destination);
            File.Move(temporary, target, overwrite: true);
            return target;
        }
        finally
        {
            try { if (File.Exists(temporary)) File.Delete(temporary); }
            catch (IOException) { }
            catch (UnauthorizedAccessException) { }
        }
    }

    private static async Task StopRunningAppAsync()
    {
        foreach (var process in Process.GetProcessesByName("SonicFlow.Windows"))
        {
            using (process)
            {
                try
                {
                    if (process.HasExited) continue;
                    process.CloseMainWindow();
                    if (!await Task.Run(() => process.WaitForExit(1200)))
                    {
                        process.Kill(entireProcessTree: true);
                        await process.WaitForExitAsync().WaitAsync(TimeSpan.FromSeconds(5));
                    }
                }
                catch (InvalidOperationException) { }
                catch (System.ComponentModel.Win32Exception) { }
                catch (TimeoutException) { }
            }
        }
    }

    private static Task<DeploymentResult> AwaitDeploymentAsync(
        Windows.Foundation.IAsyncOperationWithProgress<DeploymentResult, DeploymentProgress> operation,
        Action<uint> onProgress)
    {
        var completion = new TaskCompletionSource<DeploymentResult>(TaskCreationOptions.RunContinuationsAsynchronously);
        operation.Progress = (_, progress) => onProgress(progress.percentage);
        operation.Completed = (asyncOperation, status) =>
        {
            try
            {
                if (status == Windows.Foundation.AsyncStatus.Completed)
                    completion.TrySetResult(asyncOperation.GetResults());
                else if (status == Windows.Foundation.AsyncStatus.Canceled)
                    completion.TrySetCanceled();
                else
                    completion.TrySetException(asyncOperation.ErrorCode ?? new InvalidOperationException("A implantação do pacote falhou."));
            }
            catch (Exception ex)
            {
                completion.TrySetException(ex);
            }
        };
        return completion.Task;
    }

    private void UpdateDeploymentProgress(uint percentage)
    {
        if (IsDisposed || !IsHandleCreated) return;
        try
        {
            BeginInvoke(new Action(() =>
            {
                var value = (int)Math.Clamp(percentage, 0, 100);
                _progress.Value = value;
                _status.Text = TextForLanguage($"Instalando o SonicFlow… {value}%", $"Installing SonicFlow… {value}%");
            }));
        }
        catch (InvalidOperationException) { }
    }

    private string TextForLanguage(string portuguese, string english) => _english.Checked ? english : portuguese;

    private static void WriteInstallerLog(string stage, Exception exception)
    {
        try
        {
            var directory = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "SonicFlow");
            Directory.CreateDirectory(directory);
            File.AppendAllText(Path.Combine(directory, "installer.log"), $"{DateTimeOffset.Now:O} | {stage}{Environment.NewLine}{exception}{Environment.NewLine}{Environment.NewLine}");
        }
        catch { }
    }

    private void UpdateLanguageLabels()
    {
        var english = _english.Checked;
        Text = english ? "SonicFlow Installer" : "Instalador do SonicFlow";
        _heading.Text = english ? "Install SonicFlow" : "Instalar SonicFlow";
        _description.Text = english ? "Install SonicFlow to control your QCY headphones on Windows." : "Instale o SonicFlow para controlar seus fones QCY no Windows.";
        _languageLabel.Text = english ? "App language" : "Idioma do aplicativo";
        _install.Text = english ? "Install SonicFlow" : "Instalar SonicFlow";
        _status.Text = english ? "Choose the app language." : "Escolha o idioma do app.";
    }

    private void OnUserPreferenceChanged(object? sender, UserPreferenceChangedEventArgs e)
    {
        if (e.Category is not (UserPreferenceCategory.Color or UserPreferenceCategory.General)) return;
        if (IsDisposed || !IsHandleCreated) return;
        try { BeginInvoke(ApplySystemTheme); } catch (InvalidOperationException) { }
    }

    private void ApplySystemTheme()
    {
        var dark = false;
        try
        {
            using var key = Registry.CurrentUser.OpenSubKey(@"Software\Microsoft\Windows\CurrentVersion\Themes\Personalize");
            dark = key?.GetValue("AppsUseLightTheme") is int light && light == 0;
        }
        catch { }

        var background = SystemInformation.HighContrast
            ? SystemColors.Window
            : dark ? Color.FromArgb(24, 24, 28) : Color.FromArgb(247, 247, 249);
        var surface = SystemInformation.HighContrast
            ? SystemColors.Window
            : dark ? Color.FromArgb(34, 35, 41) : Color.White;
        var foreground = SystemInformation.HighContrast
            ? SystemColors.WindowText
            : dark ? Color.FromArgb(244, 244, 248) : Color.FromArgb(30, 30, 34);
        var secondary = SystemInformation.HighContrast
            ? SystemColors.WindowText
            : dark ? Color.FromArgb(190, 191, 200) : Color.FromArgb(83, 84, 92);
        var accent = SystemColors.Highlight;
        if (!SystemInformation.HighContrast)
        {
            try
            {
                using var key = Registry.CurrentUser.OpenSubKey(@"Software\Microsoft\Windows\DWM");
                if (key?.GetValue("AccentColor") is int rawAccent)
                    accent = Color.FromArgb(rawAccent);
            }
            catch { }
        }

        BackColor = background;
        ForeColor = foreground;
        foreach (Control control in Controls)
        {
            control.BackColor = control is FlowLayoutPanel ? background : surface;
            control.ForeColor = foreground;
        }
        _heading.BackColor = background;
        _description.BackColor = background;
        _description.ForeColor = secondary;
        _languageLabel.BackColor = background;
        _status.BackColor = background;
        _status.ForeColor = secondary;
        foreach (var radio in new[] { _portuguese, _english })
        {
            radio.BackColor = background;
            radio.ForeColor = foreground;
            radio.FlatStyle = FlatStyle.Flat;
        }
        _install.SetAccentColor(accent);
        _install.ForeColor = IsLight(accent) ? Color.FromArgb(22, 22, 22) : Color.White;
        Invalidate(true);
    }

    private static bool IsLight(Color color) => (0.2126 * color.R + 0.7152 * color.G + 0.0722 * color.B) > 160;

    private static async Task<string> ExtractResourceAsync(string directory, string fileName)
    {
        Directory.CreateDirectory(directory);
        var target = Path.Combine(directory, fileName);
        await using var destination = new FileStream(target, FileMode.CreateNew, FileAccess.Write, FileShare.None);
        await using var source = Assembly.GetExecutingAssembly().GetManifestResourceStream($"SonicFlowInstaller.Resources.{fileName}")
            ?? throw new FileNotFoundException($"Arquivo de instalação ausente: {fileName}");
        await source.CopyToAsync(destination);
        return target;
    }
}

internal sealed class RoundedActionButton : Button
{
    private bool _hovered;
    private bool _pressed;
    private Color _accentColor = SystemColors.Highlight;

    internal void SetAccentColor(Color color)
    {
        _accentColor = color;
        Invalidate();
    }

    public RoundedActionButton()
    {
        FlatStyle = FlatStyle.Flat;
        FlatAppearance.BorderSize = 0;
        UseVisualStyleBackColor = false;
        TextAlign = ContentAlignment.MiddleCenter;
        Cursor = Cursors.Hand;
        AccessibleRole = AccessibleRole.PushButton;
        SetStyle(ControlStyles.UserPaint | ControlStyles.AllPaintingInWmPaint | ControlStyles.OptimizedDoubleBuffer | ControlStyles.ResizeRedraw, true);
    }

    protected override void OnPaintBackground(PaintEventArgs e) => e.Graphics.Clear(Parent?.BackColor ?? BackColor);

    protected override void OnPaint(PaintEventArgs e)
    {
        e.Graphics.SmoothingMode = SmoothingMode.AntiAlias;
        var bounds = ClientRectangle;
        bounds.Inflate(-1, -1);
        using var path = CreateRoundedPath(bounds, Math.Min(14, Height / 2));
        var color = !Enabled ? ControlPaint.Dark(_accentColor, 0.15f) : _pressed ? ControlPaint.Dark(_accentColor, 0.10f) : _hovered ? ControlPaint.Light(_accentColor, 0.08f) : _accentColor;
        using (var fill = new SolidBrush(color)) e.Graphics.FillPath(fill, path);
        TextRenderer.DrawText(e.Graphics, Text, Font, ClientRectangle, ForeColor,
            TextFormatFlags.HorizontalCenter | TextFormatFlags.VerticalCenter | TextFormatFlags.WordBreak | TextFormatFlags.EndEllipsis);
    }

    protected override void OnMouseEnter(EventArgs e) { _hovered = true; Invalidate(); base.OnMouseEnter(e); }
    protected override void OnMouseLeave(EventArgs e) { _hovered = false; _pressed = false; Invalidate(); base.OnMouseLeave(e); }
    protected override void OnMouseDown(MouseEventArgs e) { _pressed = true; Invalidate(); base.OnMouseDown(e); }
    protected override void OnMouseUp(MouseEventArgs e) { _pressed = false; Invalidate(); base.OnMouseUp(e); }

    protected override void OnResize(EventArgs e)
    {
        base.OnResize(e);
        using var path = CreateRoundedPath(ClientRectangle, Math.Min(14, Height / 2));
        Region?.Dispose();
        Region = new Region(path);
    }

    private static GraphicsPath CreateRoundedPath(Rectangle bounds, int radius)
    {
        var path = new GraphicsPath();
        var diameter = Math.Max(2, radius * 2);
        path.AddArc(bounds.Left, bounds.Top, diameter, diameter, 180, 90);
        path.AddArc(bounds.Right - diameter, bounds.Top, diameter, diameter, 270, 90);
        path.AddArc(bounds.Right - diameter, bounds.Bottom - diameter, diameter, diameter, 0, 90);
        path.AddArc(bounds.Left, bounds.Bottom - diameter, diameter, diameter, 90, 90);
        path.CloseFigure();
        return path;
    }
}
