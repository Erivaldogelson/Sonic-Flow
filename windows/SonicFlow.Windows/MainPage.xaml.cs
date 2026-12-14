using Microsoft.UI.Dispatching;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Input;
using Microsoft.UI.Xaml.Media;
using Windows.UI;

namespace SonicFlow_Windows;

public sealed partial class MainPage : Page
{
    private enum MainScreen { Dashboard, Buttons, Pairing }

    private readonly QcyBleController _controller = new();
    private HeadphoneState _state = new();
    private DispatcherQueueTimer? _strengthDebounce;
    private bool _updatingControls;
    private bool _showButtonsScreen;
    private bool _showPairingScreen;
    private bool _showSettingsScreen;
    private MainScreen _settingsReturnScreen = MainScreen.Dashboard;
    private bool _initialConnectionRoutingDone;
    private double _trackpadHorizontalDelta;
    private bool _trackpadBackTriggered;
    private readonly DispatcherQueueTimer _trackpadGestureResetTimer;
    private int _selectedPhysicalButton = 7;

    public MainPage()
    {
        InitializeComponent();
        _trackpadGestureResetTimer = DispatcherQueue.GetForCurrentThread().CreateTimer();
        _trackpadGestureResetTimer.Interval = TimeSpan.FromMilliseconds(260);
        _trackpadGestureResetTimer.IsRepeating = false;
        _trackpadGestureResetTimer.Tick += (_, _) =>
        {
            _trackpadHorizontalDelta = 0;
            _trackpadBackTriggered = false;
        };
        ShellNavigationView.AddHandler(UIElement.PointerWheelChangedEvent,
            new PointerEventHandler(ShellNavigationView_PointerWheelChanged), true);
        Loaded += OnLoaded;
        Unloaded += OnUnloaded;
        ActualThemeChanged += OnActualThemeChanged;
        _controller.StateChanged += OnStateChanged;
        AppLanguage.Apply(this);
        UpdateUi(_controller.State);
    }

    private void OnLoaded(object sender, RoutedEventArgs e)
    {
        var app = (App)Application.Current;
        AppLanguage.Apply(this);
        app.ApplyWindowMode(app.IsExpandedWindow, XamlRoot.RasterizationScale);
        ApplyWindowMode(app.IsExpandedWindow);
        app.AttachController(_controller, ActualTheme == ElementTheme.Dark, DispatcherQueue);
        app.FindSoundStateChanged -= OnFindSoundStateChanged;
        app.FindSoundStateChanged += OnFindSoundStateChanged;
        _controller.PairingDeviceFound -= OnPairingDeviceFound;
        _controller.PairingDeviceFound += OnPairingDeviceFound;
        FindSoundButton.Content = AppLanguage.Text(app.IsFindSoundPlaying ? "Parar som" : "Tocar som");
        FindSoundTrackingStatus.Visibility = app.IsFindSoundPlaying ? Visibility.Visible : Visibility.Collapsed;
        if (!_initialConnectionRoutingDone)
        {
            _initialConnectionRoutingDone = true;
            if (_controller.HasSavedDevice)
                _controller.StartAutoConnect();
            else
                ShowPairingScreen(startSearch: true);
        }
    }

    private void ApplyWindowMode(bool expanded)
    {
        DashboardContent.Visibility = _showButtonsScreen || _showPairingScreen || _showSettingsScreen ? Visibility.Collapsed : Visibility.Visible;
        HomeContent.Visibility = Visibility.Collapsed;
        ButtonsContent.Visibility = _showButtonsScreen ? Visibility.Visible : Visibility.Collapsed;
        PairingContent.Visibility = _showPairingScreen ? Visibility.Visible : Visibility.Collapsed;
        SettingsContent.Visibility = _showSettingsScreen ? Visibility.Visible : Visibility.Collapsed;
        PageSubtitle.Visibility = expanded ? Visibility.Visible : Visibility.Collapsed;
        AncOptionsPanel.Visibility = Visibility.Visible;
        AncHintText.Visibility = Visibility.Visible;
        GameCard.Visibility = Visibility.Visible;
        FooterText.Visibility = expanded ? Visibility.Visible : Visibility.Collapsed;
        DashboardContent.VerticalAlignment = expanded ? VerticalAlignment.Center : VerticalAlignment.Top;
        DashboardContent.Spacing = expanded ? 24 : 14;
        DeviceCard.Padding = new Thickness(expanded ? 28 : 18);
        DeviceVisualGrid.MinHeight = expanded ? 270 : 150;
        DeviceImageHalo.Width = expanded ? 250 : 140;
        DeviceImageHalo.Height = expanded ? 250 : 140;
        DeviceImageHalo.CornerRadius = new CornerRadius(expanded ? 125 : 70);
        HeadphoneImage.Width = expanded ? 230 : 132;
        HeadphoneImage.Height = expanded ? 260 : 150;
    }

    private void OpenButtons_Click(object sender, RoutedEventArgs e)
    {
        _showButtonsScreen = true;
        _showSettingsScreen = false;
        HomeContent.Visibility = Visibility.Collapsed;
        SettingsContent.Visibility = Visibility.Collapsed;
        DashboardContent.Visibility = Visibility.Collapsed;
        ButtonsContent.Visibility = Visibility.Visible;
        SelectPhysicalButton(7);
    }

    private void BackToHome_Click(object sender, RoutedEventArgs e)
    {
        _showButtonsScreen = false;
        ButtonsContent.Visibility = Visibility.Collapsed;
        DashboardContent.Visibility = Visibility.Visible;
    }

    private void SelectMultiFunction_Click(object sender, RoutedEventArgs e) => SelectPhysicalButton(7);
    private void SelectVolumeUp_Click(object sender, RoutedEventArgs e) => SelectPhysicalButton(5);
    private void SelectVolumeDown_Click(object sender, RoutedEventArgs e) => SelectPhysicalButton(3);

    private void SelectPhysicalButton(int key)
    {
        _selectedPhysicalButton = key;
        var multi = key == 7;
        var volumeUp = key == 5;
        UpdateChip(MultiChipSurface, multi);
        UpdateChip(VolumeUpChipSurface, volumeUp);
        UpdateChip(VolumeDownChipSurface, key == 3);
        MultiSelected.Visibility = multi ? Visibility.Visible : Visibility.Collapsed;
        VolumeUpSelected.Visibility = volumeUp ? Visibility.Visible : Visibility.Collapsed;
        VolumeDownSelected.Visibility = key == 3 ? Visibility.Visible : Visibility.Collapsed;
        var multiGlyph = new SolidColorBrush(Color.FromArgb(255, multi ? (byte)56 : (byte)107, multi ? (byte)30 : (byte)102, multi ? (byte)114 : (byte)112));
        MultiRing.Stroke = multiGlyph;
        MultiCenter.Fill = multiGlyph;
        var plusColor = new SolidColorBrush(Color.FromArgb(255, volumeUp ? (byte)56 : (byte)107, volumeUp ? (byte)30 : (byte)102, volumeUp ? (byte)114 : (byte)112));
        VolumePlusVertical.Stroke = VolumePlusHorizontal.Stroke = plusColor;
        var minusSelected = key == 3;
        VolumeMinusLine.Stroke = new SolidColorBrush(Color.FromArgb(255, minusSelected ? (byte)56 : (byte)107, minusSelected ? (byte)30 : (byte)102, minusSelected ? (byte)114 : (byte)112));
        UpdateGuide(MultiGuide, MultiGuideDot, multi);
        UpdateGuide(VolumeUpGuide, VolumeUpGuideDot, volumeUp);
        UpdateGuide(VolumeDownGuide, VolumeDownGuideDot, key == 3);
        ButtonSectionTitle.Text = multi ? "MULTIFUNÇÃO" : volumeUp ? "VOLUME +" : "VOLUME −";
        RenderButtonActions();
    }

    private static void UpdateChip(Border surface, bool selected)
    {
        surface.Background = selected ? new SolidColorBrush(Color.FromArgb(255, 208, 188, 255)) : new SolidColorBrush(Color.FromArgb(0, 0, 0, 0));
        surface.BorderBrush = selected ? new SolidColorBrush(Color.FromArgb(255, 208, 188, 255)) : new SolidColorBrush(Color.FromArgb(255, 73, 69, 79));
        if (surface.Child is TextBlock label)
            label.Foreground = new SolidColorBrush(selected ? Color.FromArgb(255, 56, 30, 114) : Color.FromArgb(255, 230, 224, 233));
    }

    private static void UpdateGuide(Microsoft.UI.Xaml.Shapes.Line line, Microsoft.UI.Xaml.Shapes.Ellipse dot, bool selected)
    {
        var color = selected ? Color.FromArgb(255, 208, 188, 255) : Color.FromArgb(255, 107, 102, 112);
        line.Stroke = new SolidColorBrush(color);
        dot.Fill = new SolidColorBrush(color);
    }

    private void RenderButtonActions()
    {
        ButtonActionsList.Children.Clear();
        var mappings = _state.ButtonMappings ?? new Dictionary<int, int>();
        var events = _selectedPhysicalButton switch
        {
            7 => new[] { 0x0701, 0x0702, 0x0703, 0x0704 },
            5 => new[] { 0x0501 },
            _ => new[] { 0x0301 }
        };
        var defaults = new Dictionary<int, int> { [0x0501] = 5, [0x0301] = 6, [0x0701] = 1, [0x0702] = 7, [0x0703] = 4, [0x0704] = 0 };
        for (var index = 0; index < events.Length; index++)
        {
            var eventId = events[index];
            var action = mappings.TryGetValue(eventId, out var current) ? current : defaults[eventId];
            var count = _selectedPhysicalButton == 7 ? index + 1 : 1;
            var row = new Button { HorizontalContentAlignment = HorizontalAlignment.Stretch, Padding = new Thickness(0), IsEnabled = _state.IsConnected };
            Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(row, $"{ButtonSectionTitle.Text}, {count} clique{(count == 1 ? "" : "s")}, {ActionLabel(action)}");
            var border = new Border { Background = new SolidColorBrush(Color.FromArgb(255, 43, 41, 48)), CornerRadius = new CornerRadius(24), Padding = new Thickness(16, 12, 16, 12), MinHeight = 72 };
            var layout = new Grid { ColumnSpacing = 14 };
            layout.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(60) });
            layout.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
            layout.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
            var badge = new Border { Width = 60, Height = 40, CornerRadius = new CornerRadius(20), Background = new SolidColorBrush(Color.FromArgb(255, 56, 30, 114)), VerticalAlignment = VerticalAlignment.Center };
            var dots = new StackPanel { Orientation = Orientation.Horizontal, HorizontalAlignment = HorizontalAlignment.Center, VerticalAlignment = VerticalAlignment.Center, Spacing = 5 };
            for (var dot = 0; dot < count; dot++) dots.Children.Add(new Microsoft.UI.Xaml.Shapes.Ellipse { Width = 8, Height = 8, Fill = new SolidColorBrush(Color.FromArgb(255, 208, 188, 255)) });
            badge.Child = dots;
            Grid.SetColumn(badge, 0);
            var description = new StackPanel { Spacing = 3, VerticalAlignment = VerticalAlignment.Center };
            description.Children.Add(new TextBlock { Text = $"{count} {(count == 1 ? "clique" : "cliques")}", FontSize = 16, FontWeight = Microsoft.UI.Text.FontWeights.SemiBold, Foreground = new SolidColorBrush(action == 0 ? Color.FromArgb(255, 147, 143, 153) : Color.FromArgb(255, 230, 224, 233)) });
            var actionRow = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 7 };
            actionRow.Children.Add(new FontIcon { Glyph = ActionGlyph(action), FontSize = 18, Foreground = new SolidColorBrush(Color.FromArgb(255, 208, 188, 255)) });
            actionRow.Children.Add(new TextBlock { Text = ActionLabel(action), FontSize = 14, Foreground = new SolidColorBrush(Color.FromArgb(255, 202, 196, 208)), VerticalAlignment = VerticalAlignment.Center });
            description.Children.Add(actionRow);
            Grid.SetColumn(description, 1);
            var chevron = new FontIcon { Glyph = "\uE0E3", FontSize = 16, Foreground = new SolidColorBrush(Color.FromArgb(255, 202, 196, 208)), VerticalAlignment = VerticalAlignment.Center };
            Grid.SetColumn(chevron, 2);
            layout.Children.Add(badge); layout.Children.Add(description); layout.Children.Add(chevron);
            border.Child = layout;
            row.Content = border;
            row.Click += async (_, _) => await ChooseButtonActionAsync(eventId, action, count);
            ButtonActionsList.Children.Add(row);
        }
    }

    private async Task ChooseButtonActionAsync(int eventId, int selectedAction, int clickCount)
    {
        var choices = new[] { (5, "Aumentar volume"), (6, "Diminuir volume"), (3, "Próxima faixa"), (2, "Faixa anterior"), (1, "Reproduzir / pausar"), (4, "Assistente de voz"), (7, "Game mode"), (11, "Alternar ANC"), (0, "Nenhuma ação") };
        var picker = new ComboBox { HorizontalAlignment = HorizontalAlignment.Stretch, SelectedValuePath = "Tag" };
        foreach (var (action, label) in choices) picker.Items.Add(new ComboBoxItem { Content = label, Tag = action.ToString() });
        picker.SelectedValue = selectedAction.ToString();
        var dialog = new ContentDialog
        {
            Title = $"{ButtonSectionTitle.Text}: {clickCount} {AppLanguage.Text(clickCount == 1 ? "clique" : "cliques")}",
            Content = picker,
            PrimaryButtonText = AppLanguage.Text("Salvar"),
            CloseButtonText = AppLanguage.Text("Cancelar"),
            DefaultButton = ContentDialogButton.Primary,
            XamlRoot = XamlRoot
        };
        if (await dialog.ShowAsync() != ContentDialogResult.Primary || !int.TryParse(picker.SelectedValue?.ToString(), out var actionId)) return;
        await _controller.SetButtonMappingAsync(eventId, actionId);
    }

    private static string ActionLabel(int action) => action switch
    {
        1 => AppLanguage.Text("Reproduzir / pausar"), 2 => AppLanguage.Text("Faixa anterior"), 3 => AppLanguage.Text("Próxima faixa"), 4 => AppLanguage.Text("Assistente de voz"),
        5 => AppLanguage.Text("Aumentar volume"), 6 => AppLanguage.Text("Diminuir volume"), 7 => "Game mode", 11 => AppLanguage.Text("Alternar ANC"), _ => AppLanguage.Text("Nenhuma ação")
    };

    private static string ActionGlyph(int action) => action switch
    {
        1 => "\uE768", 7 => "\uE7FC", 4 => "\uE945", 0 => "\uE711", _ => "\uE8A5"
    };

    private void ShellNavigationView_ItemInvoked(NavigationView sender, NavigationViewItemInvokedEventArgs args)
    {
        if (!args.IsSettingsInvoked)
            return;

        // Keep the visible destination as navigation state. A newly selected headset
        // can be shown on the dashboard before its BLE details finish saving, so
        // HasSavedDevice is not a reliable way to decide where Settings should return.
        _settingsReturnScreen = _showPairingScreen
            ? MainScreen.Pairing
            : _showButtonsScreen
                ? MainScreen.Buttons
                : MainScreen.Dashboard;
        _showSettingsScreen = true;
        _showPairingScreen = false;
        _showButtonsScreen = false;
        HomeContent.Visibility = ButtonsContent.Visibility = PairingContent.Visibility = DashboardContent.Visibility = Visibility.Collapsed;
        SettingsContent.Visibility = Visibility.Visible;
        SettingsNameBox.Text = _controller.CustomDisplayName;
        SettingsNameBox.PlaceholderText = _state.DeviceName;
        SettingsLanguagePicker.SelectedIndex = AppLanguage.Current == "en" ? 1 : 0;
        SettingsExpandedToggle.IsOn = ((App)Application.Current).IsExpandedWindow;
        SettingsReconnectToggle.IsOn = _controller.AutoReconnectEnabled;
        SettingsForgetDeviceButton.IsEnabled = _controller.HasSavedDevice;
        SettingsReleaseButton.Content = AppLanguage.Text(_controller.IsGattPaused ? "Conectar aqui" : "Liberar fone");
        AppLanguage.Apply(SettingsContent);
    }

    private void SettingsBack_Click(object sender, RoutedEventArgs e) => LeaveSettings();

    private void LeaveSettings()
    {
        _showSettingsScreen = false;
        SettingsContent.Visibility = Visibility.Collapsed;
        var returnToPairing = _settingsReturnScreen == MainScreen.Pairing && !_controller.State.IsConnected;
        _showPairingScreen = returnToPairing;
        _showButtonsScreen = _settingsReturnScreen == MainScreen.Buttons;
        PairingContent.Visibility = _showPairingScreen ? Visibility.Visible : Visibility.Collapsed;
        ButtonsContent.Visibility = _showButtonsScreen ? Visibility.Visible : Visibility.Collapsed;
        DashboardContent.Visibility = !_showPairingScreen && !_showButtonsScreen ? Visibility.Visible : Visibility.Collapsed;

        if (_showPairingScreen && PairingDevicesList.Children.Count == 0 && !_controller.State.IsConnected)
            ShowPairingScreen(startSearch: false);
    }

    private void SettingsAddDevice_Click(object sender, RoutedEventArgs e) => ShowPairingScreen(startSearch: true);

    private async void SettingsForgetDevice_Click(object sender, RoutedEventArgs e)
    {
        var confirmation = new ContentDialog
        {
            Title = AppLanguage.Text("Apagar fone salvo"),
            Content = AppLanguage.Text("Isso remove do SonicFlow as informações de todos os fones QCY salvos. O pareamento do Windows não será removido."),
            PrimaryButtonText = AppLanguage.Text("Apagar"),
            CloseButtonText = AppLanguage.Text("Cancelar"),
            DefaultButton = ContentDialogButton.Close,
            XamlRoot = XamlRoot
        };
        if (await confirmation.ShowAsync() == ContentDialogResult.Primary)
        {
            _controller.ForgetSavedDevices();
            ShowPairingScreen(startSearch: true);
        }
    }

    private void SettingsRelease_Click(object sender, RoutedEventArgs e)
    {
        if (_controller.IsGattPaused) _controller.ResumeGattHere();
        else if (_state.IsConnected) _controller.ReleaseGattHere();
        else _ = _controller.ScanAsync();
        SettingsReleaseButton.Content = AppLanguage.Text(_controller.IsGattPaused ? "Conectar aqui" : "Liberar fone");
    }

    private void SettingsApply_Click(object sender, RoutedEventArgs e)
    {
        var app = (App)Application.Current;
        if (SettingsLanguagePicker.SelectedItem is ComboBoxItem selectedLanguage && selectedLanguage.Tag is string languageTag)
            AppLanguage.Set(languageTag);
        _controller.SetCustomDisplayName(SettingsNameBox.Text);
        _controller.SetAutoReconnectEnabled(SettingsReconnectToggle.IsOn);
        app.ApplyWindowMode(SettingsExpandedToggle.IsOn, XamlRoot.RasterizationScale);
        ApplyWindowMode(SettingsExpandedToggle.IsOn);
        AppLanguage.Apply(this);
        UpdateUi(_state);
        app.RefreshTrayLanguage();
        LeaveSettings();
    }

    private void ShellNavigationView_PointerWheelChanged(object sender, PointerRoutedEventArgs e)
    {
        if (!_showButtonsScreen && !_showSettingsScreen && !_showPairingScreen)
            return;

        var properties = e.GetCurrentPoint(ShellNavigationView).Properties;
        if (!properties.IsHorizontalMouseWheel || properties.MouseWheelDelta == 0)
            return;

        _trackpadGestureResetTimer.Stop();
        _trackpadGestureResetTimer.Start();
        if (_trackpadBackTriggered)
            return;

        _trackpadHorizontalDelta += Math.Abs(properties.MouseWheelDelta);
        if (_trackpadHorizontalDelta < 80)
            return;

        _trackpadBackTriggered = true;
        e.Handled = true;
        NavigateBack();
    }

    private void NavigateBack()
    {
        if (_showSettingsScreen)
            LeaveSettings();
        else if (_showButtonsScreen)
            BackToHome_Click(this, new RoutedEventArgs());
        else if (_showPairingScreen && _controller.HasSavedDevice)
            PairingBack_Click(this, new RoutedEventArgs());
    }

    private void DashboardGrid_SizeChanged(object sender, SizeChangedEventArgs e)
    {
        var isCompact = e.NewSize.Width < 800;
        var isNarrow = e.NewSize.Width < 560;
        if (isCompact)
        {
            DeviceColumn.MinWidth = 0;
            ControlsColumn.MinWidth = 0;
            DeviceColumn.Width = new GridLength(1, GridUnitType.Star);
            ControlsColumn.Width = new GridLength(0);
            Grid.SetRow(DeviceCard, 0);
            Grid.SetColumn(DeviceCard, 0);
            Grid.SetRowSpan(DeviceCard, 1);
            Grid.SetRow(AncCard, 1);
            Grid.SetColumn(AncCard, 0);
            Grid.SetRow(GameCard, 2);
            Grid.SetColumn(GameCard, 0);
            Grid.SetRow(FindSoundCard, 3);
            Grid.SetColumn(FindSoundCard, 0);
            Grid.SetRow(ButtonCard, 4);
            Grid.SetColumn(ButtonCard, 0);
        }
        else
        {
            DeviceColumn.MinWidth = 300;
            ControlsColumn.MinWidth = 300;
            DeviceColumn.Width = new GridLength(1.05, GridUnitType.Star);
            ControlsColumn.Width = new GridLength(1, GridUnitType.Star);
            Grid.SetRow(DeviceCard, 0);
            Grid.SetColumn(DeviceCard, 0);
            Grid.SetRowSpan(DeviceCard, 2);
            Grid.SetRow(AncCard, 0);
            Grid.SetColumn(AncCard, 1);
            Grid.SetRow(GameCard, 1);
            Grid.SetColumn(GameCard, 1);
            Grid.SetRow(FindSoundCard, 2);
            Grid.SetColumn(FindSoundCard, 1);
            Grid.SetRow(ButtonCard, 3);
            Grid.SetColumn(ButtonCard, 1);
        }

        if (isNarrow)
        {
            Grid.SetRow(AncScenePicker, 1);
            Grid.SetColumn(AncScenePicker, 0);
            Grid.SetColumnSpan(AncScenePicker, 2);
            AncScenePicker.Width = double.NaN;
            AncScenePicker.HorizontalAlignment = HorizontalAlignment.Stretch;
            Grid.SetRow(AncStrengthSlider, 1);
            Grid.SetColumn(AncStrengthSlider, 0);
            Grid.SetColumnSpan(AncStrengthSlider, 2);
            AncStrengthSlider.Width = double.NaN;
            AncStrengthSlider.HorizontalAlignment = HorizontalAlignment.Stretch;

            Grid.SetRow(GameModeToggle, 1);
            Grid.SetColumn(GameModeToggle, 0);
            Grid.SetColumnSpan(GameModeToggle, 3);
            GameModeToggle.HorizontalAlignment = HorizontalAlignment.Center;
        }
        else
        {
            NoiseModeColumn1.Width = new GridLength(1, GridUnitType.Star);
            NoiseModeColumn2.Width = new GridLength(1, GridUnitType.Star);
            Grid.SetRow(OffModeRadio, 0);
            Grid.SetColumn(OffModeRadio, 0);
            Grid.SetRow(AncModeRadio, 0);
            Grid.SetColumn(AncModeRadio, 1);
            Grid.SetRow(TransparencyModeRadio, 0);
            Grid.SetColumn(TransparencyModeRadio, 2);
            OffModeRadio.HorizontalAlignment = AncModeRadio.HorizontalAlignment = TransparencyModeRadio.HorizontalAlignment = HorizontalAlignment.Center;

            Grid.SetRow(AncScenePicker, 0);
            Grid.SetColumn(AncScenePicker, 1);
            Grid.SetColumnSpan(AncScenePicker, 1);
            AncScenePicker.Width = 200;
            AncScenePicker.HorizontalAlignment = HorizontalAlignment.Right;
            Grid.SetRow(AncStrengthSlider, 0);
            Grid.SetColumn(AncStrengthSlider, 1);
            Grid.SetColumnSpan(AncStrengthSlider, 1);
            AncStrengthSlider.Width = 200;
            AncStrengthSlider.HorizontalAlignment = HorizontalAlignment.Right;

            Grid.SetRow(GameModeToggle, 0);
            Grid.SetColumn(GameModeToggle, 2);
            Grid.SetColumnSpan(GameModeToggle, 1);
            GameModeToggle.HorizontalAlignment = HorizontalAlignment.Right;
        }
    }

    private void OnUnloaded(object sender, RoutedEventArgs e)
    {
        _strengthDebounce?.Stop();
        ActualThemeChanged -= OnActualThemeChanged;
        ((App)Application.Current).FindSoundStateChanged -= OnFindSoundStateChanged;
        _controller.PairingDeviceFound -= OnPairingDeviceFound;
        ((App)Application.Current).DetachController(_controller);
        _controller.StateChanged -= OnStateChanged;
        _controller.Dispose();
    }

    private void OnActualThemeChanged(FrameworkElement sender, object args) =>
        ((App)Application.Current).UpdateTrayTheme(ActualTheme == ElementTheme.Dark);

    private void OnStateChanged(HeadphoneState state)
    {
        DispatcherQueue.TryEnqueue(() =>
        {
            _state = state;
            if (_showPairingScreen)
            {
                if (state.IsConnected)
                {
                    _showPairingScreen = false;
                    PairingContent.Visibility = Visibility.Collapsed;
                    DashboardContent.Visibility = Visibility.Visible;
                }
                else
                {
                    PairingAnimation.IsFound = state.Status.StartsWith("Conectando", StringComparison.OrdinalIgnoreCase);
                    PairingRetryButton.IsEnabled = !state.IsSearching;
                    if (PairingDevicesList.Children.Count == 0)
                        PairingEmptyText.Text = AppLanguage.Text(state.IsSearching
                            ? state.Status.StartsWith("Conectando", StringComparison.OrdinalIgnoreCase)
                                ? "Conectando ao fone…"
                                : "Procurando fones QCY por Bluetooth LE…"
                            : state.Status.StartsWith("Não conectou", StringComparison.OrdinalIgnoreCase) || state.Status.StartsWith("Não foi possível", StringComparison.OrdinalIgnoreCase)
                                ? "Não foi possível conectar. Tente selecionar o fone novamente."
                                : "Nenhum fone QCY encontrado. Verifique o modo de pareamento e tente novamente.");
                }
            }
            UpdateUi(state);
        });
    }

    private void OnPairingDeviceFound(QcyDiscoveredDevice device) => DispatcherQueue.TryEnqueue(() => AddPairingDevice(device));

    private void AddPairingDevice(QcyDiscoveredDevice device)
    {
        if (PairingDevicesList.Children.OfType<Button>().Any(button => button.Tag is QcyDiscoveredDevice existing && existing.Address == device.Address))
            return;

        PairingEmptyText.Text = AppLanguage.Text("Selecione o fone QCY que deseja conectar.");
        var button = new Button
        {
            Tag = device,
            HorizontalAlignment = HorizontalAlignment.Stretch,
            HorizontalContentAlignment = HorizontalAlignment.Stretch,
            Padding = new Thickness(14, 10, 14, 10),
            Background = Application.Current.Resources["ControlFillColorSecondaryBrush"] as Brush,
            BorderBrush = Application.Current.Resources["CardStrokeColorDefaultBrush"] as Brush,
            BorderThickness = new Thickness(1),
            CornerRadius = new CornerRadius(14)
        };
        var row = new Grid { ColumnSpacing = 12 };
        row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        row.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        row.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        row.Children.Add(new FontIcon { Glyph = "\uE7F6", FontSize = 20, VerticalAlignment = VerticalAlignment.Center });
        var detail = new StackPanel { Spacing = 2, VerticalAlignment = VerticalAlignment.Center };
        detail.Children.Add(new TextBlock { Text = device.Name, FontSize = 15, FontWeight = Microsoft.UI.Text.FontWeights.SemiBold });
        detail.Children.Add(new TextBlock { Text = AppLanguage.Text("Toque para emparelhar"), FontSize = 12, Foreground = Application.Current.Resources["TextFillColorSecondaryBrush"] as Brush });
        Grid.SetColumn(detail, 1);
        row.Children.Add(detail);
        var arrow = new FontIcon { Glyph = "\uE0E3", FontSize = 16, VerticalAlignment = VerticalAlignment.Center };
        Grid.SetColumn(arrow, 2);
        row.Children.Add(arrow);
        button.Content = row;
        button.Click += PairingDevice_Click;
        PairingDevicesList.Children.Add(button);
    }

    private void ShowPairingScreen(bool startSearch)
    {
        _showPairingScreen = true;
        _showSettingsScreen = false;
        _showButtonsScreen = false;
        HomeContent.Visibility = ButtonsContent.Visibility = DashboardContent.Visibility = Visibility.Collapsed;
        PairingContent.Visibility = Visibility.Visible;
        PairingBackButton.Visibility = _controller.HasSavedDevice ? Visibility.Visible : Visibility.Collapsed;
        PairingManageSavedButton.Visibility = _controller.HasSavedDevice ? Visibility.Visible : Visibility.Collapsed;
        PairingTitle.Text = AppLanguage.Text(_controller.HasSavedDevice ? "Adicionar headphone e buds" : "Emparelhar QCY H3");
        PairingDescription.Text = AppLanguage.Text("Ligue o fone e deixe-o em modo de pareamento. Depois, selecione-o na lista.");
        PairingAnimation.IsFound = false;
        PairingAnimation.DeviceName = "QCY H3";
        if (startSearch)
            BeginPairingSearch();
    }

    private void BeginPairingSearch()
    {
        PairingDevicesList.Children.Clear();
        PairingEmptyText.Text = AppLanguage.Text("Procurando fones QCY por Bluetooth LE…");
        PairingRetryButton.IsEnabled = false;
        PairingAnimation.IsFound = false;
        _controller.StartPairingScan();
    }

    private async void PairingDevice_Click(object sender, RoutedEventArgs e)
    {
        if (sender is not Button { Tag: QcyDiscoveredDevice device }) return;
        PairingAnimation.DeviceName = device.Name;
        PairingAnimation.IsFound = true;
        PairingEmptyText.Text = AppLanguage.Text("Conectando ao fone…");
        PairingRetryButton.IsEnabled = false;
        foreach (var item in PairingDevicesList.Children.OfType<Button>()) item.IsEnabled = false;

        // Move into the controls as soon as the user chooses a discovered headset.
        // GATT setup continues asynchronously and its connection state is shown there.
        _showPairingScreen = false;
        PairingContent.Visibility = Visibility.Collapsed;
        DashboardContent.Visibility = Visibility.Visible;
        await _controller.ConnectPairingDeviceAsync(device);
        if (!_controller.State.IsConnected)
        {
            PairingAnimation.IsFound = false;
            UpdateUi(_controller.State);
        }
    }

    private void PairingRetry_Click(object sender, RoutedEventArgs e) => BeginPairingSearch();

    private void PairingBack_Click(object sender, RoutedEventArgs e)
    {
        _controller.CancelPairingScan();
        _showPairingScreen = false;
        PairingContent.Visibility = Visibility.Collapsed;
        DashboardContent.Visibility = Visibility.Visible;
        _controller.StartAutoConnect();
    }

    private void PairingManageSaved_Click(object sender, RoutedEventArgs e) => PairingBack_Click(sender, e);

    private void OnFindSoundStateChanged(bool isPlaying) => DispatcherQueue.TryEnqueue(() =>
    {
        FindSoundButton.Content = AppLanguage.Text(isPlaying ? "Parar som" : "Tocar som");
        FindSoundButton.IsEnabled = isPlaying || _state.IsConnected;
        FindSoundTrackingStatus.Visibility = isPlaying ? Visibility.Visible : Visibility.Collapsed;
    });

    private void UpdateUi(HeadphoneState state)
    {
        _state = state;
        _updatingControls = true;
        try
        {
            SettingsForgetDeviceButton.IsEnabled = _controller.HasSavedDevice;
            SettingsReleaseButton.Content = AppLanguage.Text(state.IsGattPaused ? "Conectar aqui" : "Liberar fone");
            DeviceNameText.Text = state.DeviceName;
            DeviceStatusText.Text = AppLanguage.Text(state.Status);
            ConnectionPillText.Text = AppLanguage.Text(state.IsGattPaused ? "Pausado" : state.IsConnected ? "Conectado" : state.IsSearching ? "Procurando" : "Desconectado");
            ConnectionDot.Fill = new SolidColorBrush(state.IsConnected
                ? Color.FromArgb(255, 16, 124, 16)
                : state.IsSearching
                    ? Color.FromArgb(255, 202, 80, 16)
                    : Color.FromArgb(255, 138, 138, 138));
            ConnectButton.IsEnabled = !state.IsSearching;
            ConnectButton.Content = AppLanguage.Text(state.IsGattPaused ? "Conectar aqui" : state.IsConnected ? "Liberar fone" : state.IsSearching ? "Conectando…" : "Conectar");

            BatteryText.Text = state.Battery is int battery ? $"{battery}%" : "—";
            var batteryLevel = state.Battery is int level ? Math.Clamp(level, 0, 100) : 0;
            BatteryGlyphFill.Width = Math.Round(17 * batteryLevel / 100d);
            BatteryGlyphFill.Background = BatteryLevelBrush(batteryLevel);
            FindSoundButton.IsEnabled = state.IsConnected || ((App)Application.Current).IsFindSoundPlaying;
            FindSoundButton.Content = AppLanguage.Text(((App)Application.Current).IsFindSoundPlaying ? "Parar som" : "Tocar som");
            FindSoundTrackingStatus.Visibility = ((App)Application.Current).IsFindSoundPlaying ? Visibility.Visible : Visibility.Collapsed;
            BatteryChargingText.Text = AppLanguage.Text(state.IsCharging
                ? "O fone está carregando."
                : state.Battery is not null
                    ? "Nível informado pelo QCY H3."
                    : "Os dados da bateria aparecem quando o fone se conecta.");

            OffModeRadio.IsEnabled = state.IsConnected;
            AncModeRadio.IsEnabled = state.IsConnected;
            TransparencyModeRadio.IsEnabled = state.IsConnected;
            var ancOptionsEnabled = state.IsConnected && state.NoiseMode == 1;
            AncScenePicker.IsEnabled = ancOptionsEnabled;
            AncStrengthSlider.IsEnabled = ancOptionsEnabled;
            AncOptionsPanel.Opacity = ancOptionsEnabled ? 1.0 : 0.52;
            GameModeToggle.IsEnabled = state.IsConnected;
            var mappings = state.ButtonMappings ?? new Dictionary<int, int>();
            SetButtonAction(VolumeUpAction, mappings, 0x0501, 5);
            SetButtonAction(VolumeDownAction, mappings, 0x0301, 6);
            SetButtonAction(MfbSingleAction, mappings, 0x0701, 1);
            SetButtonAction(MfbDoubleAction, mappings, 0x0702, 7);
            SetButtonAction(MfbTripleAction, mappings, 0x0703, 4);
            SetButtonAction(MfbQuadAction, mappings, 0x0704, 0);
            VolumeUpAction.IsEnabled = VolumeDownAction.IsEnabled = MfbSingleAction.IsEnabled = MfbDoubleAction.IsEnabled = MfbTripleAction.IsEnabled = MfbQuadAction.IsEnabled = state.IsConnected;
            AncHintText.Text = AppLanguage.Text(state.IsConnected
                ? state.ViaAndroidBridge
                    ? "O Android mantém o Bluetooth; os comandos chegam pela rede Wi-Fi local."
                    : "Os modos são enviados diretamente pelo Bluetooth LE."
                : "Conecte o QCY H3 para enviar os controles ANC.");

            OffModeRadio.IsChecked = state.NoiseMode == 2;
            AncModeRadio.IsChecked = state.NoiseMode == 1;
            TransparencyModeRadio.IsChecked = state.NoiseMode == 3;
            OffModeIcon.IsSelected = state.NoiseMode == 2;
            AncModeIcon.IsSelected = state.NoiseMode == 1;
            TransparencyModeIcon.IsSelected = state.NoiseMode == 3;
            SetNoiseModeLabel(OffModeRadio, "Desligado");
            SetNoiseModeLabel(TransparencyModeRadio, "Som ambiente");
            SetNoiseModeLabel(AncModeRadio, "Cancelamento de ruído");
            AncScenePicker.SelectedIndex = Math.Clamp(state.AncScene - 1, 0, 4);
            AncStrengthSlider.Value = Math.Clamp(state.AncStrength, 0, 2);
            AncStrengthText.Text = $"{AppLanguage.Text("Intensidade")} {Math.Clamp(state.AncStrength, 0, 2) + 1}/3";
            GameModeToggle.IsOn = state.GameMode == true;
        }
        finally
        {
            _updatingControls = false;
        }
        AppLanguage.Apply(this);
    }

    private static void SetNoiseModeLabel(RadioButton radio, string key)
    {
        var localized = AppLanguage.Text(key);
        Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(radio, localized);
        Microsoft.UI.Xaml.Controls.ToolTipService.SetToolTip(radio, localized);
    }

    private async void ConnectButton_Click(object sender, RoutedEventArgs e)
    {
        if (_state.IsGattPaused)
            _controller.ResumeGattHere();
        else if (_state.IsConnected)
            _controller.ReleaseGattHere();
        else
            await _controller.ScanAsync();
    }

    private async void FindSound_Click(object sender, RoutedEventArgs e)
    {
        var app = (App)Application.Current;
        if (app.IsFindSoundPlaying)
        {
            app.StopFindSound();
            return;
        }

        FindSoundButton.IsEnabled = false;
        try
        {
            var result = await app.StartFindSoundAsync();
            if (result != FindSoundStartResult.Started)
                await new ContentDialog
                {
                    Title = AppLanguage.Text(result switch
                    {
                        FindSoundStartResult.AudioPlaying => "Áudio em reprodução",
                        FindSoundStartResult.HeadphoneOutputUnavailable => "Saída do fone indisponível",
                        _ => "Erro ao localizar fone"
                    }),
                    Content = AppLanguage.Text(result switch
                    {
                        FindSoundStartResult.AudioPlaying => "Pause o áudio antes de tocar o som para localizar o fone.",
                        FindSoundStartResult.HeadphoneOutputUnavailable => "Conecte o fone QCY como saída de áudio do Windows para tocar o som com segurança.",
                        _ => "Não foi possível iniciar o som no fone. Verifique a conexão de áudio e tente novamente."
                    }),
                    CloseButtonText = AppLanguage.Text("Fechar"),
                    XamlRoot = XamlRoot
                }.ShowAsync();
        }
        finally
        {
            FindSoundButton.IsEnabled = _state.IsConnected;
        }
    }

    private static SolidColorBrush BatteryLevelBrush(int level) => new(level <= 15
        ? Color.FromArgb(255, 244, 67, 54)
        : Color.FromArgb(255, 48, 209, 88));

    private void NoiseMode_Checked(object sender, RoutedEventArgs e)
    {
        if (_updatingControls || !_state.IsConnected || sender is not RadioButton radio)
            return;

        var mode = radio.Name switch
        {
            "OffModeRadio" => 2,
            "AncModeRadio" => 1,
            "TransparencyModeRadio" => 3,
            _ => 2
        };
        var scene = mode == 3 ? 1 : Math.Clamp(AncScenePicker.SelectedIndex + 1, 1, 5);
        var strength = mode == 3 ? 4 : (int)Math.Round(AncStrengthSlider.Value);
        _ = _controller.SetNoiseModeAsync(mode, scene, strength);
    }

    private void AncScenePicker_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (_updatingControls || !_state.IsConnected || _state.NoiseMode != 1 || AncScenePicker.SelectedIndex < 0)
            return;
        ScheduleAncStrengthWrite();
    }

    private void AncStrengthSlider_ValueChanged(object sender, Microsoft.UI.Xaml.Controls.Primitives.RangeBaseValueChangedEventArgs e)
    {
        if (AncStrengthText is not null)
            AncStrengthText.Text = $"Intensidade {Math.Clamp((int)Math.Round(e.NewValue), 0, 2) + 1}/3";
        if (!_updatingControls && _state.IsConnected && _state.NoiseMode == 1)
            ScheduleAncStrengthWrite();
    }

    private void ScheduleAncStrengthWrite()
    {
        _strengthDebounce ??= CreateStrengthDebounce();
        _strengthDebounce.Stop();
        _strengthDebounce.Start();
    }

    private DispatcherQueueTimer CreateStrengthDebounce()
    {
        var timer = DispatcherQueue.CreateTimer();
        timer.Interval = TimeSpan.FromMilliseconds(280);
        timer.IsRepeating = false;
        timer.Tick += async (_, _) =>
        {
            if (_state.IsConnected && _state.NoiseMode == 1)
                await _controller.SetNoiseModeAsync(1, Math.Clamp(AncScenePicker.SelectedIndex + 1, 1, 5), (int)Math.Round(AncStrengthSlider.Value));
        };
        return timer;
    }

    private async void GameModeToggle_Toggled(object sender, RoutedEventArgs e)
    {
        if (!_updatingControls && _state.IsConnected)
            await _controller.SetGameModeAsync(GameModeToggle.IsOn);
    }

    private static void SetButtonAction(ComboBox picker, IReadOnlyDictionary<int, int> mappings, int eventId, int defaultAction)
    {
        picker.SelectedValue = (mappings.TryGetValue(eventId, out var action) ? action : defaultAction).ToString();
    }

    private async void ButtonAction_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (_updatingControls || !_state.IsConnected || sender is not ComboBox picker ||
            !int.TryParse(picker.Tag?.ToString(), out var eventId) ||
            !int.TryParse(picker.SelectedValue?.ToString(), out var action)) return;
        await _controller.SetButtonMappingAsync(eventId, action);
    }

    private void ShellNavigationView_SelectionChanged(NavigationView sender, NavigationViewSelectionChangedEventArgs args)
    {
        // The Windows edition keeps its core QCY H3 controls on one responsive page.
    }
}
