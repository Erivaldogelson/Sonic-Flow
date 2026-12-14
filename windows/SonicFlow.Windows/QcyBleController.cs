using System.Collections.Concurrent;
using Windows.Devices.Bluetooth;
using Windows.Devices.Bluetooth.Advertisement;
using Windows.Devices.Bluetooth.GenericAttributeProfile;
using Windows.Devices.Enumeration;
using Windows.Foundation.Metadata;
using Windows.Storage;
using Windows.Storage.Streams;
using System.Net;
using System.Net.Sockets;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace SonicFlow_Windows;

public sealed record HeadphoneState(
    bool IsSearching = false,
    bool IsConnected = false,
    bool IsAudioConnected = false,
    string Status = "Pronto para conectar",
    string DeviceName = "QCY H3",
    int? Battery = null,
    bool IsCharging = false,
    int? NoiseMode = null,
    int AncScene = 3,
    int AncStrength = 2,
    bool? GameMode = null,
    bool ViaAndroidBridge = false,
    Dictionary<int, int>? ButtonMappings = null,
    bool IsGattPaused = false,
    bool AutoReconnectEnabled = true);

public sealed record QcyDiscoveredDevice(string Name, ulong Address, BluetoothAddressType AddressType);
public sealed record QcySavedDevice(string Name, string DeviceId, string Address, int AddressType);

/// <summary>Windows BLE transport for QCY H3 and its JieLi RCSP control protocol.</summary>
public sealed class QcyBleController : IDisposable
{
    private static readonly Guid ServiceUuid = Guid.Parse("0000A001-0000-1000-8000-00805F9B34FB");
    private static readonly Guid LegacyServiceUuid = Guid.Parse("0000A002-0000-1000-8000-00805F9B34FB");
    private static readonly Guid WriteUuid = Guid.Parse("00001001-0000-1000-8000-00805F9B34FB");
    private static readonly Guid NotifyUuid = Guid.Parse("00001002-0000-1000-8000-00805F9B34FB");
    private static readonly Guid LegacyWriteUuid = Guid.Parse("00000001-0000-1000-8000-00805F9B34FB");
    private static readonly Guid LegacyNotifyUuid = Guid.Parse("00000002-0000-1000-8000-00805F9B34FB");
    private static readonly Guid BatteryServiceUuid = Guid.Parse("0000180F-0000-1000-8000-00805F9B34FB");
    private static readonly Guid BatteryLevelUuid = Guid.Parse("00002A19-0000-1000-8000-00805F9B34FB");
    private const string SavedBleDeviceIdKey = "QcyH3BleDeviceId";
    private const string SavedBleAddressKey = "QcyH3BleAddress";
    private const string SavedBleAddressTypeKey = "QcyH3BleAddressType";
    private const string SavedDevicesKey = "SavedQcyDevices";
    private const string DisplayNameSetting = "QcyH3DisplayName";
    private const string GattPausedSetting = "QcyH3GattPaused";
    private const string AutoReconnectSetting = "QcyH3AutoReconnect";

    private readonly SemaphoreSlim _connectGate = new(1, 1);
    private readonly SemaphoreSlim _writeGate = new(1, 1);
    private readonly ConcurrentDictionary<ulong, byte> _attemptedAddresses = new();
    private readonly ConcurrentDictionary<string, byte> _classicAttempts = new();
    private readonly ConcurrentDictionary<string, int> _advertisementSummary = new();
    private readonly List<byte> _receiveBuffer = [];
    private BluetoothLEAdvertisementWatcher? _watcher;
    private DeviceWatcher? _connectedBluetoothWatcher;
    private BluetoothLEDevice? _device;
    private GattDeviceService? _service;
    private GattCharacteristic? _writeCharacteristic;
    private GattCharacteristic? _notifyCharacteristic;
    private CancellationTokenSource? _scanCancellation;
    private HeadphoneState _state = new();
    private string? _expectedClassicAddress;
    private ulong? _classicBluetoothAddress;
    private string? _lastConnectionError;
    private int _advertisementsSeen;
    private int _qcyAdvertisementsSeen;
    private int _qcyNameAdvertisementsSeen;
    private int _addressMismatchCount;
    private string _pairedBleSummary = "não consultado";
    private byte _sequence = 1;
    private bool _disposed;
    private volatile bool _pairingSelectionRequired;
    private readonly ConcurrentDictionary<ulong, byte> _pairingAddresses = new();
    private bool _userDisconnected;
    private bool _bridgeSeen;
    private bool _bridgeActive;
    private bool _bridgeAttempting;
    private DateTime _bridgeRetryAfterUtc;
    private DateTime _lastBridgeConnectedUtc;
    private bool _bridgeDisconnectRequested;
    private int _retryingConnection;
    private volatile bool _relaxedClassicAddressMatch;
    private CancellationTokenSource? _bridgeCancellation;
    private TcpClient? _bridgeClient;
    private StreamReader? _bridgeReader;
    private StreamWriter? _bridgeWriter;
    private readonly SemaphoreSlim _bridgeWriteGate = new(1, 1);

    public event Action<HeadphoneState>? StateChanged;
    public event Action<QcyDiscoveredDevice>? PairingDeviceFound;
    public event Func<Task<string?>>? BridgePinRequested;

    public HeadphoneState State => _state;
    public bool HasSavedDevice => GetSavedDevices().Count > 0 ||
        ApplicationData.Current.LocalSettings.Values[SavedBleDeviceIdKey] is string savedId && !string.IsNullOrWhiteSpace(savedId) ||
        ApplicationData.Current.LocalSettings.Values[SavedBleAddressKey] is string savedAddress && !string.IsNullOrWhiteSpace(savedAddress);
    public IReadOnlyList<QcySavedDevice> SavedDevices => GetSavedDevices();
    public string CustomDisplayName => ApplicationData.Current.LocalSettings.Values[DisplayNameSetting] as string ?? string.Empty;

    public bool IsGattPaused => ApplicationData.Current.LocalSettings.Values[GattPausedSetting] is bool paused && paused;
    public bool AutoReconnectEnabled => ApplicationData.Current.LocalSettings.Values[AutoReconnectSetting] is not bool enabled || enabled;

    public void StartAutoConnect()
    {
        if (_disposed)
            return;
        if (IsGattPaused)
        {
            Publish(new HeadphoneState(IsAudioConnected: _state.IsAudioConnected, DeviceName: _state.DeviceName,
                Status: "Fone liberado para outro aparelho", IsGattPaused: true, AutoReconnectEnabled: AutoReconnectEnabled));
            return;
        }
        if (!AutoReconnectEnabled) return;
        if (!HasSavedDevice) return;

        _ = StartAutoConnectAsync();
    }

    private async Task StartAutoConnectAsync()
    {
        // Give Android's local Wi-Fi bridge first chance; only one app should own the H3 GATT link.
        await Task.Delay(2200);
        if (_bridgeSeen || _bridgeActive || _disposed || IsGattPaused || !AutoReconnectEnabled)
            return;
        try
        {
            var selector = BluetoothDevice.GetDeviceSelectorFromConnectionStatus(BluetoothConnectionStatus.Connected);
            var devices = await DeviceInformation.FindAllAsync(selector);
            foreach (var info in devices)
            {
                if (!LooksLikeQcy(info.Name))
                    continue;

                using var classicDevice = await BluetoothDevice.FromIdAsync(info.Id);
                if (classicDevice is null)
                    continue;

                // The Windows "connected" endpoint is usually the BR/EDR audio device.
                // QCY exposes its control service on a separate LE address, carried in
                // the manufacturer's advertisement. Never try GATT against the audio address.
                _expectedClassicAddress = FormatBluetoothAddress(classicDevice.BluetoothAddress);
                _classicBluetoothAddress = classicDevice.BluetoothAddress;
                Publish(_state with { IsAudioConnected = true, Status = $"{info.Name} está conectado ao Windows; procurando o canal BLE de controle…", DeviceName = info.Name });
                break;
            }
        }
        catch (Exception) { /* The live BLE scan continues if the classic connection list is unavailable. */ }

        if (_classicBluetoothAddress is not null)
        {
            var deviceName = _state.DeviceName;
            if (await ConnectSavedBleEndpointAsync(deviceName))
                return;
            if (_state.IsSearching)
                Publish(_state with { IsSearching = false });
        }
        StartConnectedBluetoothWatcher();
        await ScanAsync();
    }

    public void StartBridgeMonitoring()
    {
        if (_disposed || IsGattPaused || !AutoReconnectEnabled || _bridgeCancellation is not null)
            return;
        _bridgeCancellation = new CancellationTokenSource();
        _ = DiscoverBridgeAsync(_bridgeCancellation.Token);
    }

    private async Task DiscoverBridgeAsync(CancellationToken cancellationToken)
    {
        try
        {
            using var udp = new UdpClient(QcyLanBridge.DiscoveryPort);
            while (!cancellationToken.IsCancellationRequested)
            {
                var packet = await udp.ReceiveAsync(cancellationToken);
                if (System.Text.Encoding.UTF8.GetString(packet.Buffer) != QcyLanBridge.Presence)
                    continue;
                _bridgeSeen = true;
                if (!_bridgeActive && !_bridgeAttempting)
                    _ = AttachBridgeAsync(packet.RemoteEndPoint, cancellationToken);
            }
        }
        catch (OperationCanceledException) { }
        catch (Exception ex)
        {
            if (!_disposed)
                Publish(_state with { Status = $"A descoberta da ponte Android falhou: {ex.Message}" });
        }
    }

    private async Task AttachBridgeAsync(IPEndPoint endpoint, CancellationToken cancellationToken)
    {
        if (_bridgeAttempting || _bridgeActive || _disposed || DateTime.UtcNow < _bridgeRetryAfterUtc)
            return;
        _bridgeAttempting = true;
        _bridgeRetryAfterUtc = DateTime.UtcNow.AddSeconds(15);
        try
        {
            var savedPin = ApplicationData.Current.LocalSettings.Values[QcyLanBridge.PinSetting] as string;
            string? pin = savedPin;
            if (string.IsNullOrWhiteSpace(pin))
            {
                var requestPin = BridgePinRequested;
                pin = requestPin is null ? null : await requestPin.Invoke();
            }
            if (string.IsNullOrWhiteSpace(pin))
            {
                Publish(_state with { IsSearching = false, IsConnected = false, Status = "Android encontrado. Abra o SonicFlow no Windows e informe o código exibido no Android." });
                return;
            }

            var client = new TcpClient();
            await client.ConnectAsync(endpoint.Address, QcyLanBridge.TcpPort, cancellationToken);
            var stream = client.GetStream();
            var reader = new StreamReader(stream, System.Text.Encoding.UTF8, leaveOpen: true);
            var writer = new StreamWriter(stream, System.Text.Encoding.UTF8, leaveOpen: true) { AutoFlush = true };
            await writer.WriteLineAsync(new JsonObject { ["type"] = "auth", ["pin"] = pin }.ToJsonString());
            var response = await reader.ReadLineAsync(cancellationToken);
            var accepted = response is not null && JsonNode.Parse(response)?["ok"]?.GetValue<bool>() == true;
            if (!accepted && !string.IsNullOrWhiteSpace(savedPin))
            {
                ApplicationData.Current.LocalSettings.Values.Remove(QcyLanBridge.PinSetting);
                var requestPin = BridgePinRequested;
                pin = requestPin is null ? null : await requestPin.Invoke();
                if (!string.IsNullOrWhiteSpace(pin))
                {
                    client.Dispose();
                    client = new TcpClient();
                    await client.ConnectAsync(endpoint.Address, QcyLanBridge.TcpPort, cancellationToken);
                    stream = client.GetStream();
                    reader = new StreamReader(stream, System.Text.Encoding.UTF8, leaveOpen: true);
                    writer = new StreamWriter(stream, System.Text.Encoding.UTF8, leaveOpen: true) { AutoFlush = true };
                    await writer.WriteLineAsync(new JsonObject { ["type"] = "auth", ["pin"] = pin }.ToJsonString());
                    response = await reader.ReadLineAsync(cancellationToken);
                    accepted = response is not null && JsonNode.Parse(response)?["ok"]?.GetValue<bool>() == true;
                }
            }
            if (!accepted)
            {
                client.Dispose();
                Publish(_state with { IsSearching = false, IsConnected = false, Status = "Código de pareamento não aceito pelo Android." });
                return;
            }

            _bridgeClient?.Dispose();
            _bridgeClient = client;
            _bridgeReader = reader;
            _bridgeWriter = writer;
            _bridgeActive = true;
            ApplicationData.Current.LocalSettings.Values[QcyLanBridge.PinSetting] = pin;
            StopWatcher();
            _scanCancellation?.Cancel();
            ReleaseConnection();
            if (!string.IsNullOrWhiteSpace(CustomDisplayName))
                _ = SendBridgeCommandAsync(new JsonObject { ["type"] = "rename", ["name"] = CustomDisplayName });
            Publish(_state with { IsSearching = true, IsConnected = false, Status = "Ponte Android conectada. Sincronizando o QCY H3…" });
            _ = ReadBridgeStatesAsync(reader, cancellationToken);
        }
        catch (Exception ex)
        {
            if (!_disposed)
                Publish(_state with { IsSearching = false, IsConnected = false, Status = $"Não foi possível conectar à ponte Android: {ex.Message}" });
        }
        finally { _bridgeAttempting = false; }
    }

    private async Task ReadBridgeStatesAsync(StreamReader reader, CancellationToken cancellationToken)
    {
        try
        {
            while (!cancellationToken.IsCancellationRequested && ReferenceEquals(reader, _bridgeReader))
            {
                var line = await reader.ReadLineAsync(cancellationToken);
                if (line is null) break;
                using var document = JsonDocument.Parse(line);
                var json = document.RootElement;
                if (json.TryGetProperty("type", out var type) && type.GetString() == "state")
                {
                    int? OptionalInt(string name) => json.TryGetProperty(name, out var value) && value.ValueKind == JsonValueKind.Number ? value.GetInt32() : null;
                    var next = new HeadphoneState(
                        IsSearching: json.GetProperty("searching").GetBoolean(),
                        IsConnected: json.GetProperty("connected").GetBoolean(),
                        IsAudioConnected: _state.IsAudioConnected,
                        Status: json.GetProperty("message").GetString() ?? "Android conectado ao QCY H3",
                        DeviceName: json.TryGetProperty("displayName", out var displayName) ? displayName.GetString() ?? "QCY H3" : json.GetProperty("deviceName").GetString() ?? "QCY H3",
                        Battery: OptionalInt("battery"),
                        IsCharging: json.GetProperty("charging").GetBoolean(),
                        NoiseMode: OptionalInt("ancMode"),
                        AncScene: json.GetProperty("ancScene").GetInt32(),
                        AncStrength: json.GetProperty("ancStrength").GetInt32(),
                        GameMode: json.TryGetProperty("gameMode", out var game) && game.ValueKind is JsonValueKind.True or JsonValueKind.False ? game.GetBoolean() : null,
                        ViaAndroidBridge: true);
                    if (json.TryGetProperty("displayName", out var remoteName) && remoteName.ValueKind == JsonValueKind.String)
                        ApplicationData.Current.LocalSettings.Values[DisplayNameSetting] = remoteName.GetString() ?? string.Empty;
                    if (next.IsConnected)
                    {
                        _lastBridgeConnectedUtc = DateTime.UtcNow;
                        _bridgeDisconnectRequested = false;
                        Publish(next);
                    }
                    else if (_state.IsConnected && _state.ViaAndroidBridge && !_bridgeDisconnectRequested && DateTime.UtcNow - _lastBridgeConnectedUtc < TimeSpan.FromSeconds(6))
                    {
                        // Keep the tray controls steady while Android reopens GATT after an H3 command.
                        Publish(_state with { IsSearching = true, Status = "Reconectando os controles do QCY H3…" });
                    }
                    else Publish(next);
                }
            }
        }
        catch (Exception) { }
        if (ReferenceEquals(reader, _bridgeReader))
        {
            _bridgeReader = null;
            _bridgeWriter = null;
            _bridgeClient?.Dispose();
            _bridgeClient = null;
            _bridgeActive = false;
            Publish(_state with { IsSearching = true, IsConnected = false, Status = "Ponte Android desconectada. Procurando novamente…" });
        }
    }

    private async Task SendBridgeCommandAsync(JsonObject command)
    {
        var writer = _bridgeWriter;
        if (!_bridgeActive || writer is null) return;
        await _bridgeWriteGate.WaitAsync();
        try { await writer.WriteLineAsync(command.ToJsonString()); }
        catch (Exception ex) { Publish(_state with { Status = $"Falha na ponte Wi-Fi: {ex.Message}" }); }
        finally { _bridgeWriteGate.Release(); }
    }

    private void StartConnectedBluetoothWatcher()
    {
        if (_connectedBluetoothWatcher is not null)
            return;

        try
        {
            var watcher = DeviceInformation.CreateWatcher(
                BluetoothDevice.GetDeviceSelectorFromConnectionStatus(BluetoothConnectionStatus.Connected));
            watcher.Added += OnConnectedBluetoothDeviceAdded;
            watcher.Updated += OnConnectedBluetoothDeviceUpdated;
            watcher.Removed += OnConnectedBluetoothDeviceRemoved;
            watcher.Start();
            _connectedBluetoothWatcher = watcher;
        }
        catch (Exception) { /* BLE advertisements remain available if device watching is unavailable. */ }
    }

    private void OnConnectedBluetoothDeviceAdded(DeviceWatcher sender, DeviceInformation info) =>
        _ = RememberConnectedQcyAsync(info.Id, info.Name);

    private void OnConnectedBluetoothDeviceUpdated(DeviceWatcher sender, DeviceInformationUpdate update) =>
        _ = ReadConnectedBluetoothDeviceAsync(update.Id);

    private void OnConnectedBluetoothDeviceRemoved(DeviceWatcher sender, DeviceInformationUpdate update)
    {
        _classicAttempts.TryRemove(update.Id, out _);
        _ = RefreshAudioConnectionStatusAsync();
    }

    private async Task RefreshAudioConnectionStatusAsync()
    {
        try
        {
            await Task.Delay(500);
            var selector = BluetoothDevice.GetDeviceSelectorFromConnectionStatus(BluetoothConnectionStatus.Connected);
            var devices = await DeviceInformation.FindAllAsync(selector);
            if (_state.IsAudioConnected && !devices.Any(info => LooksLikeQcy(info.Name)))
                Publish(_state with { IsAudioConnected = false });
        }
        catch { }
    }

    private async Task ReadConnectedBluetoothDeviceAsync(string id)
    {
        try
        {
            var info = await DeviceInformation.CreateFromIdAsync(id);
            if (info is not null && LooksLikeQcy(info.Name))
                await RememberConnectedQcyAsync(info.Id, info.Name);
        }
        catch (Exception) { }
    }

    private async Task RememberConnectedQcyAsync(string id, string? name)
    {
        if (_disposed || !LooksLikeQcy(name) || !_classicAttempts.TryAdd(id, 0))
            return;

        try
        {
            using var classicDevice = await BluetoothDevice.FromIdAsync(id);
            if (classicDevice is null)
                return;

            _expectedClassicAddress = FormatBluetoothAddress(classicDevice.BluetoothAddress);
            _classicBluetoothAddress = classicDevice.BluetoothAddress;
            Publish(_state with { IsAudioConnected = true, DeviceName = name!, Status = $"{name} conectado ao Windows; reconectando os controles…" });
            if (!_state.IsSearching && !_state.IsConnected)
                _ = ConnectSavedOrScanAsync(name!);
        }
        catch (Exception) { /* The LE advertisement watcher remains the fallback. */ }
    }

    private async Task ConnectSavedOrScanAsync(string deviceName)
    {
        if (await ConnectSavedBleEndpointAsync(deviceName))
            return;
        if (_state.IsSearching)
            Publish(_state with { IsSearching = false });
        await ScanAsync();
    }

    private async Task<bool> ConnectSavedBleEndpointAsync(string deviceName)
    {
        if (_disposed || _state.IsConnected)
            return _state.IsConnected;

        var values = ApplicationData.Current.LocalSettings.Values;
        var savedDeviceId = values[SavedBleDeviceIdKey] as string;
        if (!string.IsNullOrWhiteSpace(savedDeviceId))
        {
            try
            {
                var savedDevice = await BluetoothLEDevice.FromIdAsync(savedDeviceId);
                if (savedDevice is not null)
                {
                    await ConnectDeviceAsync(savedDevice.BluetoothAddress, savedDevice.BluetoothAddressType, deviceName, savedDevice);
                    if (_state.IsConnected)
                        return true;
                }
            }
            catch (Exception ex) { _lastConnectionError = $"reconexão pelo ID BLE salvo: {ex.Message}"; }
        }

        if (values[SavedBleAddressKey] is string savedAddress &&
            ulong.TryParse(savedAddress, System.Globalization.NumberStyles.HexNumber, null, out var address))
        {
            var addressType = values[SavedBleAddressTypeKey] is int rawType && Enum.IsDefined(typeof(BluetoothAddressType), rawType)
                ? (BluetoothAddressType)rawType
                : BluetoothAddressType.Public;
            try
            {
                await ConnectDeviceAsync(address, addressType, deviceName);
                return _state.IsConnected;
            }
            catch (Exception ex) { _lastConnectionError = $"reconexão pelo endereço BLE salvo: {ex.Message}"; }
        }
        return false;
    }

    public async Task ScanAsync()
    {
        if (_disposed || IsGattPaused || _state.IsSearching || _state.IsConnected)
            return;
        if (_bridgeSeen)
        {
            Publish(_state with { IsSearching = true, Status = "Procurando o SonicFlow Android na rede Wi-Fi…" });
            return;
        }

        _attemptedAddresses.Clear();
        _lastConnectionError = null;
        Interlocked.Exchange(ref _advertisementsSeen, 0);
        Interlocked.Exchange(ref _qcyAdvertisementsSeen, 0);
        Interlocked.Exchange(ref _qcyNameAdvertisementsSeen, 0);
        Interlocked.Exchange(ref _addressMismatchCount, 0);
        _advertisementSummary.Clear();
        StopWatcher();
        Publish(_state with { IsSearching = true, Status = "Procurando QCY H3 por Bluetooth…" });

        try
        {
            _watcher = new BluetoothLEAdvertisementWatcher { ScanningMode = BluetoothLEScanningMode.Active };
            if (ApiInformation.IsPropertyPresent("Windows.Devices.Bluetooth.Advertisement.BluetoothLEAdvertisementWatcher", "AllowExtendedAdvertisements"))
                _watcher.AllowExtendedAdvertisements = true;
            _watcher.Received += OnAdvertisementReceived;
            _watcher.Stopped += OnWatcherStopped;
            _watcher.Start();

            _scanCancellation?.Cancel();
            _scanCancellation?.Dispose();
            _scanCancellation = new CancellationTokenSource();
            _ = StopScanAfterTimeoutAsync(_scanCancellation.Token);
        }
        catch (Exception ex)
        {
            StopWatcher();
            Publish(_state with { IsSearching = false, Status = $"Bluetooth indisponível: {ex.Message}" });
        }

        // Also check previously paired LE devices; some QCY firmware omits its name from advertisements.
        await ConnectPairedQcyDevicesAsync();
    }

    public void StartPairingScan()
    {
        if (_disposed) return;
        if (_state.IsConnected) DisconnectByUser();
        _pairingSelectionRequired = true;
        _userDisconnected = false;
        _expectedClassicAddress = null;
        _relaxedClassicAddressMatch = true;
        _pairingAddresses.Clear();
        if (_state.IsSearching)
        {
            _scanCancellation?.Cancel();
            StopWatcher();
            Publish(_state with { IsSearching = false });
        }
        _ = ScanAsync();
    }

    public void CancelPairingScan()
    {
        _pairingSelectionRequired = false;
        _scanCancellation?.Cancel();
        StopWatcher();
        if (_state.IsSearching)
            Publish(_state with { IsSearching = false, Status = "Busca de pareamento cancelada" });
    }

    public async Task ConnectPairingDeviceAsync(QcyDiscoveredDevice device)
    {
        if (_disposed || _state.IsConnected) return;
        _scanCancellation?.Cancel();
        StopWatcher();
        _userDisconnected = false;
        await ConnectDeviceAsync(device.Address, device.AddressType, device.Name);
        if (_state.IsConnected)
        {
            _pairingSelectionRequired = false;
        }
        else
        {
            StopWatcher();
            _scanCancellation?.Cancel();
            _pairingSelectionRequired = true;
            Publish(_state with { IsSearching = false });
        }
    }

    public void ForgetSavedDevices()
    {
        _userDisconnected = true;
        _pairingSelectionRequired = false;
        _scanCancellation?.Cancel();
        StopWatcher();
        ReleaseConnection();
        var values = ApplicationData.Current.LocalSettings.Values;
        values.Remove(SavedBleDeviceIdKey);
        values.Remove(SavedBleAddressKey);
        values.Remove(SavedBleAddressTypeKey);
        values.Remove(SavedDevicesKey);
        values.Remove(DisplayNameSetting);
        values.Remove(GattPausedSetting);
        Publish(new HeadphoneState(Status: "Nenhum fone salvo", AutoReconnectEnabled: AutoReconnectEnabled));
    }

    private static IReadOnlyList<QcySavedDevice> GetSavedDevices()
    {
        var values = ApplicationData.Current.LocalSettings.Values;
        if (values[SavedDevicesKey] is string json)
        {
            try
            {
                var saved = JsonSerializer.Deserialize<List<QcySavedDevice>>(json);
                if (saved is { Count: > 0 }) return saved;
            }
            catch { }
        }

        if (values[SavedBleDeviceIdKey] is string id && !string.IsNullOrWhiteSpace(id))
        {
            var address = values[SavedBleAddressKey] as string ?? string.Empty;
            var type = values[SavedBleAddressTypeKey] is int savedType ? savedType : (int)BluetoothAddressType.Public;
            return [new QcySavedDevice("QCY H3", id, address, type)];
        }
        return [];
    }

    private static void StoreSavedDevice(BluetoothLEDevice device, string advertisedName)
    {
        var values = ApplicationData.Current.LocalSettings.Values;
        var id = device.DeviceId;
        var address = device.BluetoothAddress.ToString("X12");
        var type = (int)device.BluetoothAddressType;
        var name = string.IsNullOrWhiteSpace(device.Name) ? advertisedName : device.Name;
        var saved = GetSavedDevices().Where(item =>
            !string.Equals(item.DeviceId, id, StringComparison.OrdinalIgnoreCase) &&
            !string.Equals(item.Address, address, StringComparison.OrdinalIgnoreCase)).ToList();
        saved.Add(new QcySavedDevice(name, id, address, type));
        values[SavedDevicesKey] = JsonSerializer.Serialize(saved);
        values[SavedBleDeviceIdKey] = id;
        values[SavedBleAddressKey] = address;
        values[SavedBleAddressTypeKey] = type;
    }

    private async Task ConnectPairedQcyDevicesAsync()
    {
        try
        {
            var pairedSelector = BluetoothLEDevice.GetDeviceSelectorFromPairingState(true);
            var pairedDevices = await DeviceInformation.FindAllAsync(pairedSelector);
            var discoveredDevices = await DeviceInformation.FindAllAsync(BluetoothLEDevice.GetDeviceSelector());
            var devices = pairedDevices.Concat(discoveredDevices)
                .GroupBy(info => info.Id, StringComparer.OrdinalIgnoreCase)
                .Select(group => group.First())
                .ToArray();
            var classicAddress = _expectedClassicAddress?.Replace(":", "", StringComparison.Ordinal);
            var qcyCandidates = devices.Where(info => LooksLikeQcy(info.Name) || LooksLikeQcy(info.Id) ||
                (!string.IsNullOrEmpty(classicAddress) && info.Id.Contains(classicAddress, StringComparison.OrdinalIgnoreCase))).ToArray();
            _pairedBleSummary = $"pareados {pairedDevices.Count}; encontrados {discoveredDevices.Count}; candidatos {qcyCandidates.Length}" +
                (qcyCandidates.Length == 0 ? "" : $" [{string.Join(" | ", qcyCandidates.Take(3).Select(item => $"{item.Name}: {item.Id}"))}]");

            foreach (var info in qcyCandidates)
            {
                if (_state.IsConnected || !_state.IsSearching)
                    break;
                try
                {
                    var device = await BluetoothLEDevice.FromIdAsync(info.Id);
                    if (device is null)
                    {
                        _lastConnectionError = $"o Windows não abriu o dispositivo BLE pareado {info.Name}";
                        continue;
                    }
                    if (_pairingSelectionRequired)
                    {
                        RaisePairingDeviceFound(device.BluetoothAddress, device.BluetoothAddressType,
                            string.IsNullOrWhiteSpace(info.Name) ? "QCY H3" : info.Name);
                        device.Dispose();
                        continue;
                    }
                    await ConnectDeviceAsync(device.BluetoothAddress, device.BluetoothAddressType, info.Name, device);
                }
                catch (Exception ex) { _lastConnectionError = $"dispositivo BLE pareado: {ex.Message}"; }
            }
        }
        catch (Exception) { /* The watcher is the primary discovery path. */ }
    }

    private void OnAdvertisementReceived(BluetoothLEAdvertisementWatcher sender, BluetoothLEAdvertisementReceivedEventArgs args)
    {
        Interlocked.Increment(ref _advertisementsSeen);
        var name = args.Advertisement.LocalName;
        if (LooksLikeQcy(name))
            Interlocked.Increment(ref _qcyNameAdvertisementsSeen);
        foreach (var section in args.Advertisement.ManufacturerData)
            _advertisementSummary.AddOrUpdate($"0x{section.CompanyId:X4}/{section.Data.Length} bytes", 1, (_, count) => count + 1);
        var qcyAdvert = TryReadQcyAdvertisement(args.Advertisement);
        if (qcyAdvert is not null)
            Interlocked.Increment(ref _qcyAdvertisementsSeen);
        if (!LooksLikeQcy(name) && qcyAdvert is null)
            return;
        if (qcyAdvert is not null && !_relaxedClassicAddressMatch && _expectedClassicAddress is not null &&
            !qcyAdvert.Value.Addresses.Contains(_expectedClassicAddress, StringComparer.OrdinalIgnoreCase))
        {
            Interlocked.Increment(ref _addressMismatchCount);
            return;
        }
        if (!_attemptedAddresses.TryAdd(args.BluetoothAddress, 0))
            return;

        var addressType = ApiInformation.IsPropertyPresent("Windows.Devices.Bluetooth.Advertisement.BluetoothLEAdvertisementReceivedEventArgs", "BluetoothAddressType")
            ? args.BluetoothAddressType
            : BluetoothAddressType.Public;
        var deviceName = string.IsNullOrWhiteSpace(name) ? "QCY H3" : name;
        if (_pairingSelectionRequired)
        {
            RaisePairingDeviceFound(args.BluetoothAddress, addressType, deviceName);
            return;
        }
        _ = ConnectDeviceAsync(args.BluetoothAddress, addressType, deviceName);
    }

    private void RaisePairingDeviceFound(ulong address, BluetoothAddressType addressType, string name)
    {
        if (_pairingAddresses.TryAdd(address, 0))
            PairingDeviceFound?.Invoke(new QcyDiscoveredDevice(name, address, addressType));
    }

    private static (int VendorId, string[] Addresses)? TryReadQcyAdvertisement(BluetoothLEAdvertisement advertisement)
    {
        foreach (var section in advertisement.ManufacturerData)
        {
            if (section.CompanyId != 0x521C || section.Data.Length < 20)
                continue;

            var bytes = new byte[(int)section.Data.Length];
            using (var dataReader = DataReader.FromBuffer(section.Data))
                dataReader.ReadBytes(bytes);
            var vendorId = (bytes[0] << 8) | bytes[1];
            if (vendorId is not (0x4173 or 0x4178 or 0x4175))
                continue;

            var padded = new byte[24];
            Array.Copy(bytes, padded, Math.Min(bytes.Length, padded.Length));
            static string Address(byte[] data, params int[] indexes) =>
                string.Join(":", indexes.Select(i => data[i].ToString("X2")));
            var classic = Address(padded, 12, 11, 13, 16, 15, 14);
            var other = Address(padded, 19, 18, 20, 23, 22, 21);
            return (vendorId, other == "00:00:00:00:00:00" ? [classic] : [classic, other]);
        }
        return null;
    }

    private static string FormatBluetoothAddress(ulong address) =>
        string.Join(":", Enumerable.Range(0, 6).Reverse().Select(shift => ((address >> (shift * 8)) & 0xFF).ToString("X2")));

    private void OnWatcherStopped(BluetoothLEAdvertisementWatcher sender, BluetoothLEAdvertisementWatcherStoppedEventArgs args)
    {
        if (!_state.IsConnected && _state.IsSearching && args.Error != BluetoothError.Success)
            Publish(_state with { IsSearching = false, Status = "A busca Bluetooth foi interrompida." });
    }

    private async Task StopScanAfterTimeoutAsync(CancellationToken cancellationToken)
    {
        try
        {
            await Task.Delay(TimeSpan.FromSeconds(22), cancellationToken);
            if (!_state.IsConnected && _state.IsSearching)
            {
                StopWatcher();
                var seen = Volatile.Read(ref _advertisementsSeen);
                var qcy = Volatile.Read(ref _qcyAdvertisementsSeen);
                var names = Volatile.Read(ref _qcyNameAdvertisementsSeen);
                var rejected = Volatile.Read(ref _addressMismatchCount);
                var manufacturerData = string.Join(", ", _advertisementSummary
                    .OrderByDescending(entry => entry.Value)
                    .Take(4)
                    .Select(entry => $"{entry.Key}: {entry.Value}"));
                if (string.IsNullOrWhiteSpace(manufacturerData))
                    manufacturerData = "nenhum anúncio continha dados de fabricante";
                var detail = _lastConnectionError is null
                    ? $"nenhum canal QCY aceito (BLE vistos: {seen}; anúncios QCY: {qcy}; nomes QCY: {names}; endereço divergente: {rejected}; fabricantes: {manufacturerData}; BLE pareados: {_pairedBleSummary})"
                    : $"{_lastConnectionError} (BLE vistos: {seen}; anúncios QCY: {qcy}; nomes QCY: {names}; endereço divergente: {rejected}; fabricantes: {manufacturerData}; BLE pareados: {_pairedBleSummary})";
                Publish(_state with { IsSearching = false, Status = $"Não conectou ao canal BLE do QCY H3: {detail}." });
                if (_pairingSelectionRequired)
                    return;
                if (rejected > 0)
                    _relaxedClassicAddressMatch = true;
                if (_classicBluetoothAddress is ulong classicAddress)
                {
                    await TryDirectBluetoothFallbackAsync(classicAddress, _state.DeviceName);
                    if (!_state.IsConnected)
                        _ = RetryWhileQcyAudioConnectedAsync();
                }
            }
        }
        catch (OperationCanceledException) { }
    }

    private async Task RetryWhileQcyAudioConnectedAsync()
    {
        if (Interlocked.Exchange(ref _retryingConnection, 1) != 0)
            return;
        try
        {
            while (!_disposed && !_state.IsConnected && !_bridgeSeen && await IsQcyAudioConnectedAsync())
            {
                await Task.Delay(TimeSpan.FromSeconds(12));
                if (!_disposed && !_state.IsConnected && !_bridgeSeen && await IsQcyAudioConnectedAsync())
                    await ScanAsync();
                else
                    return;
            }
        }
        finally { Interlocked.Exchange(ref _retryingConnection, 0); }
    }

    private static async Task<bool> IsQcyAudioConnectedAsync()
    {
        try
        {
            var selector = BluetoothDevice.GetDeviceSelectorFromConnectionStatus(BluetoothConnectionStatus.Connected);
            var devices = await DeviceInformation.FindAllAsync(selector);
            return devices.Any(device => LooksLikeQcy(device.Name));
        }
        catch (Exception) { return false; }
    }

    private async Task TryDirectBluetoothFallbackAsync(ulong address, string deviceName)
    {
        if (_disposed || _state.IsConnected || _state.IsSearching)
            return;

        Publish(_state with { IsSearching = true, Status = "Anúncio BLE indisponível; tentando o endereço do fone pareado…" });
        try
        {
            await ConnectDeviceAsync(address, BluetoothAddressType.Public, deviceName).WaitAsync(TimeSpan.FromSeconds(9));
            if (!_state.IsConnected)
            {
                Publish(_state with { IsSearching = true, Status = "Tentando resolver o endereço BLE aleatório do fone…" });
                await ConnectDeviceAsync(address, BluetoothAddressType.Random, deviceName).WaitAsync(TimeSpan.FromSeconds(9));
            }
        }
        catch (TimeoutException)
        {
            _lastConnectionError = "o Windows não respondeu à tentativa GATT pelo endereço pareado";
        }

        if (!_disposed && !_state.IsConnected)
        {
            var error = _lastConnectionError ?? "o endereço de áudio não expõe o serviço BLE A002";
            Publish(_state with { IsSearching = false, Status = $"O Windows não abriu o canal de controle do QCY H3 ({error}). BLE pareados: {_pairedBleSummary}; anúncios QCY: {Volatile.Read(ref _qcyAdvertisementsSeen)}." });
        }
    }

    private async Task ConnectDeviceAsync(ulong address, BluetoothAddressType? addressType, string advertisedName, BluetoothLEDevice? resolvedDevice = null)
    {
        if (_disposed || _state.IsConnected || _bridgeSeen || _bridgeActive)
        {
            resolvedDevice?.Dispose();
            return;
        }

        await _connectGate.WaitAsync();
        try
        {
            if (_disposed || _state.IsConnected)
            {
                resolvedDevice?.Dispose();
                return;
            }

            Publish(_state with { IsSearching = true, Status = "Conectando ao fone…", DeviceName = string.IsNullOrWhiteSpace(advertisedName) ? "QCY H3" : advertisedName });
            var device = resolvedDevice ?? (addressType is BluetoothAddressType type
                ? await BluetoothLEDevice.FromBluetoothAddressAsync(address, type)
                : await BluetoothLEDevice.FromBluetoothAddressAsync(address));
            if (device is null)
            {
                _lastConnectionError = "o Windows não abriu o endereço LE anunciado";
                Publish(_state with { Status = $"Bluetooth encontrou {advertisedName}, mas {_lastConnectionError}. Continuando a busca…" });
                return;
            }

            // Prefer the H3 endpoint used by the previously working builds; keep newer
            // QCY firmware UUIDs as a fallback.
            var services = await device.GetGattServicesForUuidAsync(LegacyServiceUuid, BluetoothCacheMode.Uncached);
            if (services.Status != GattCommunicationStatus.Success || services.Services.Count == 0)
                services = await device.GetGattServicesForUuidAsync(ServiceUuid, BluetoothCacheMode.Uncached);
            if (services.Status != GattCommunicationStatus.Success || services.Services.Count == 0)
            {
                await TryReadStandardBatteryAsync(device);
                device.Dispose();
                _lastConnectionError = $"serviço QCY A002 retornou {services.Status}";
                Publish(_state with { Status = $"{advertisedName} está no Bluetooth, mas o canal de controle BLE não respondeu ({services.Status}). Procurando novamente…" });
                return;
            }

            var service = services.Services[0];
            var openStatus = await service.OpenAsync(GattSharingMode.SharedReadAndWrite);
            if (openStatus != GattOpenStatus.Success)
            {
                service.Dispose();
                device.Dispose();
                _lastConnectionError = $"abertura GATT retornou {openStatus}";
                Publish(_state with { Status = $"Não foi possível abrir o serviço GATT do QCY H3 ({openStatus}). Procurando novamente…" });
                return;
            }

            var writeResult = await service.GetCharacteristicsForUuidAsync(WriteUuid, BluetoothCacheMode.Uncached);
            if (writeResult.Status != GattCommunicationStatus.Success || writeResult.Characteristics.Count == 0)
                writeResult = await service.GetCharacteristicsForUuidAsync(LegacyWriteUuid, BluetoothCacheMode.Uncached);
            var notifyResult = await service.GetCharacteristicsForUuidAsync(NotifyUuid, BluetoothCacheMode.Uncached);
            if (notifyResult.Status != GattCommunicationStatus.Success || notifyResult.Characteristics.Count == 0)
                notifyResult = await service.GetCharacteristicsForUuidAsync(LegacyNotifyUuid, BluetoothCacheMode.Uncached);
            if (writeResult.Status != GattCommunicationStatus.Success || writeResult.Characteristics.Count == 0)
            {
                await TryReadStandardBatteryAsync(device);
                service.Dispose();
                device.Dispose();
                _lastConnectionError = $"característica de escrita ausente ({writeResult.Status})";
                Publish(_state with { Status = "O serviço do fone respondeu, mas o canal de comandos não foi encontrado. Procurando novamente…" });
                return;
            }

            if (_bridgeSeen || _bridgeActive)
            {
                service.Dispose();
                device.Dispose();
                return;
            }

            ReleaseConnection();
            _device = device;
            _userDisconnected = false;
            _service = service;
            _writeCharacteristic = writeResult.Characteristics[0];
            StoreSavedDevice(device, advertisedName);
            _device.ConnectionStatusChanged += OnConnectionStatusChanged;

            if (notifyResult.Status == GattCommunicationStatus.Success && notifyResult.Characteristics.Count > 0)
            {
                _notifyCharacteristic = notifyResult.Characteristics[0];
                _notifyCharacteristic.ValueChanged += OnValueChanged;
                var notifyStatus = await _notifyCharacteristic.WriteClientCharacteristicConfigurationDescriptorAsync(
                    GattClientCharacteristicConfigurationDescriptorValue.Notify);
                if (notifyStatus != GattCommunicationStatus.Success)
                {
                    _notifyCharacteristic.ValueChanged -= OnValueChanged;
                    _notifyCharacteristic = null;
                }
            }

            StopWatcher();
            _scanCancellation?.Cancel();
            Publish(_state with { IsSearching = false, IsConnected = true, Status = $"Conectado a {device.Name}" , DeviceName = string.IsNullOrWhiteSpace(device.Name) ? advertisedName : device.Name });
            _relaxedClassicAddressMatch = false;
            if (!string.IsNullOrWhiteSpace(CustomDisplayName))
                await SendDeviceNameAsync(CustomDisplayName);
            await RequestNoiseModeAsync();
            await RequestBatteryAsync();
            if (_state.Battery is null)
                await TryReadStandardBatteryAsync(device);
            await RequestGameModeAsync();
            await RequestButtonMappingsAsync();
        }
        catch (Exception ex)
        {
            _lastConnectionError = ex.Message;
            if (!_state.IsConnected)
                Publish(_state with { Status = $"Não foi possível conectar: {ex.Message}" });
        }
        finally
        {
            _connectGate.Release();
        }
    }

    private void OnConnectionStatusChanged(BluetoothLEDevice sender, object args)
    {
        if (sender.ConnectionStatus != BluetoothConnectionStatus.Disconnected || _userDisconnected)
            return;
        _ = HandleDisconnectAsync();
    }

    public void DisconnectByUser()
    {
        if (_bridgeActive)
        {
            _bridgeDisconnectRequested = true;
            _ = SendBridgeCommandAsync(new JsonObject { ["type"] = "disconnect" });
            return;
        }
        _userDisconnected = true;
        _scanCancellation?.Cancel();
        StopWatcher();
        ReleaseConnection();
        Publish(new HeadphoneState(IsAudioConnected: _state.IsAudioConnected, DeviceName: _state.DeviceName, Status: "Desconectado pelo usuário"));
    }

    public void ReleaseGattHere()
    {
        ApplicationData.Current.LocalSettings.Values[GattPausedSetting] = true;
        _userDisconnected = true;
        _scanCancellation?.Cancel();
        StopWatcher();
        _bridgeCancellation?.Cancel();
        _bridgeClient?.Dispose();
        _bridgeClient = null;
        _bridgeActive = false;
        ReleaseConnection();
        Publish(new HeadphoneState(IsAudioConnected: _state.IsAudioConnected, DeviceName: _state.DeviceName,
            Status: "Fone liberado para outro aparelho", IsGattPaused: true, AutoReconnectEnabled: AutoReconnectEnabled));
    }

    public void ResumeGattHere()
    {
        ApplicationData.Current.LocalSettings.Values[GattPausedSetting] = false;
        _userDisconnected = false;
        Publish(_state with { IsSearching = true, IsConnected = false, IsGattPaused = false, Status = "Conectando ao QCY H3…" });
        _ = ScanAsync();
    }

    public void SetAutoReconnectEnabled(bool enabled)
    {
        ApplicationData.Current.LocalSettings.Values[AutoReconnectSetting] = enabled;
        if (!enabled)
        {
            _userDisconnected = true;
            _scanCancellation?.Cancel();
            StopWatcher();
            if (!_state.IsConnected) Publish(_state with { IsSearching = false, Status = "Reconexão automática desativada", AutoReconnectEnabled = false });
        }
        else if (!IsGattPaused)
        {
            _userDisconnected = false;
            StartAutoConnect();
        }
        Publish(_state with { AutoReconnectEnabled = enabled });
    }

    public void SetCustomDisplayName(string value)
    {
        var name = value.Trim();
        if (Encoding.UTF8.GetByteCount(name) > 31)
        {
            Publish(_state with { Status = "O nome do fone pode ter até 31 bytes em UTF-8." });
            return;
        }
        ApplicationData.Current.LocalSettings.Values[DisplayNameSetting] = name;
        if (_bridgeActive)
            _ = SendBridgeCommandAsync(new JsonObject { ["type"] = "rename", ["name"] = name });
        else if (_state.IsConnected && name.Length > 0)
            _ = SendDeviceNameAsync(name);
        Publish(_state with { DeviceName = name.Length == 0 ? "QCY H3" : name });
    }

    private async Task SendDeviceNameAsync(string name)
    {
        var encoded = Encoding.UTF8.GetBytes(name.Trim());
        if (encoded.Length is 0 or > 31 || !_state.IsConnected)
            return;

        // Same JieLi RCSP device-name attribute write used by the Android app:
        // attribute 1, followed by the UTF-8 bytes of the new name.
        await SendRcspAsync(0xC0, [(byte)(encoded.Length + 1), 1, .. encoded]);
        Publish(_state with { DeviceName = name.Trim(), Status = "Nome enviado ao QCY H3" });
        await Task.Delay(500);
        if (_state.IsConnected)
            await SendRcspAsync(0xC1, [0, 0, 0, 2]);
    }

    private async Task HandleDisconnectAsync()
    {
        await Task.Delay(300);
        if (_userDisconnected || IsGattPaused || !AutoReconnectEnabled)
            return;
        if (_device?.ConnectionStatus == BluetoothConnectionStatus.Disconnected)
        {
            if (_userDisconnected)
                return;
            ReleaseConnection();
            Publish(new HeadphoneState(IsSearching: true, IsAudioConnected: _state.IsAudioConnected, DeviceName: _state.DeviceName, Status: "Fone desconectado. Procurando reconectar…"));
            StartAutoConnect();
        }
    }

    public async Task SetNoiseModeAsync(int mode, int scene = 0, int strength = 0)
    {
        if (!_state.IsConnected)
            return;
        if (_bridgeActive)
        {
            await SendBridgeCommandAsync(new JsonObject { ["type"] = "mode", ["mode"] = mode, ["scene"] = scene, ["strength"] = strength });
            return;
        }
        await SendCustomAsync([0x17, 0x03, (byte)mode, (byte)scene, (byte)strength]);
        Publish(_state with { NoiseMode = mode, AncScene = scene, AncStrength = strength, Status = "Comando enviado ao fone" });
    }

    public async Task SetGameModeAsync(bool enabled)
    {
        if (!_state.IsConnected)
            return;
        if (_bridgeActive)
        {
            await SendBridgeCommandAsync(new JsonObject { ["type"] = "game", ["enabled"] = enabled });
            return;
        }
        await SendRcspAsync(0xC0, [2, 5, enabled ? (byte)2 : (byte)1]);
        Publish(_state with { GameMode = enabled, Status = "Comando do Modo Gamer enviado" });
        await Task.Delay(400);
        await RequestGameModeAsync();
    }

    public async Task SetButtonMappingAsync(int eventId, int action)
    {
        if (!_state.IsConnected || !H3ButtonEventIds.Contains(eventId) || !H3ButtonActions.Contains(action)) return;
        if (_bridgeActive)
        {
            await SendBridgeCommandAsync(new JsonObject { ["type"] = "button", ["eventId"] = eventId, ["action"] = action });
            return;
        }
        var key = (byte)((eventId >> 8) & 0xFF);
        var gesture = (byte)(eventId & 0xFF);
        var jieliAction = (byte)(action == 0 ? 0x7F : action);
        // JieLi SetADV attributes use an LTV record: length, attribute type, then value.
        // Attribute 2 is the button mapping (key, gesture, action); length 4 counts
        // its type byte plus the three value bytes. This matches the Android transport.
        await SendRcspAsync(0xC0, [4, 2, key, gesture, jieliAction]);
        await Task.Delay(400);
        await RequestButtonMappingsAsync();
    }

    private Task RequestButtonMappingsAsync() => SendRcspAsync(0xC1, [0, 0, 0, 4]);

    private Task RequestNoiseModeAsync() => SendCustomAsync([0xFE, 0x01, 0x17]);
    private Task RequestBatteryAsync() => SendRcspAsync(0xC1, [0, 0, 0, 1]);
    private Task RequestGameModeAsync() => SendRcspAsync(0xC1, [0, 0, 0, 0x20]);
    private Task SendCustomAsync(byte[] payload) => SendRcspAsync(0xFF, payload);

    private async Task TryReadStandardBatteryAsync(BluetoothLEDevice device)
    {
        try
        {
            var services = await device.GetGattServicesForUuidAsync(BatteryServiceUuid, BluetoothCacheMode.Uncached);
            if (services.Status != GattCommunicationStatus.Success || services.Services.Count == 0)
                return;

            using var service = services.Services[0];
            if (await service.OpenAsync(GattSharingMode.SharedReadOnly) != GattOpenStatus.Success)
                return;

            var characteristics = await service.GetCharacteristicsForUuidAsync(BatteryLevelUuid, BluetoothCacheMode.Uncached);
            if (characteristics.Status != GattCommunicationStatus.Success || characteristics.Characteristics.Count == 0)
                return;

            var read = await characteristics.Characteristics[0].ReadValueAsync(BluetoothCacheMode.Uncached);
            if (read.Status != GattCommunicationStatus.Success)
                return;

            using var reader = DataReader.FromBuffer(read.Value);
            if (reader.UnconsumedBufferLength == 0)
                return;

            var level = reader.ReadByte();
            if (level <= 100)
                Publish(_state with { Battery = level, IsCharging = false });
        }
        catch { }
    }

    private async Task SendRcspAsync(byte opcode, byte[] payload)
    {
        var body = new byte[payload.Length + 1];
        body[0] = _sequence++;
        payload.CopyTo(body, 1);
        var frame = new byte[8 + body.Length];
        frame[0] = 0xFE; frame[1] = 0xDC; frame[2] = 0xBA; frame[3] = 0xC0; frame[4] = opcode;
        frame[5] = (byte)(body.Length >> 8); frame[6] = (byte)body.Length;
        body.CopyTo(frame, 7); frame[^1] = 0xEF;
        await WriteFrameAsync(frame);
    }

    private async Task SendResponseAsync(byte opcode, byte requestSequence)
    {
        byte[] frame = [0xFE, 0xDC, 0xBA, 0, opcode, 0, 2, 0, requestSequence, 0xEF];
        await WriteFrameAsync(frame);
    }

    private async Task WriteFrameAsync(byte[] frame)
    {
        var characteristic = _writeCharacteristic;
        if (characteristic is null || !_state.IsConnected)
            return;

        await _writeGate.WaitAsync();
        try
        {
            using var writer = new DataWriter();
            writer.WriteBytes(frame);
            var properties = characteristic.CharacteristicProperties;
            var option = properties.HasFlag(GattCharacteristicProperties.Write)
                ? GattWriteOption.WriteWithResponse
                : GattWriteOption.WriteWithoutResponse;
            var status = await characteristic.WriteValueAsync(writer.DetachBuffer(), option);
            if (status != GattCommunicationStatus.Success)
                Publish(_state with { Status = "O canal Bluetooth não aceitou o comando." });
        }
        catch (Exception ex)
        {
            Publish(_state with { Status = $"Falha ao enviar comando: {ex.Message}" });
        }
        finally
        {
            _writeGate.Release();
        }
    }

    private void OnValueChanged(GattCharacteristic sender, GattValueChangedEventArgs args)
    {
        using var reader = DataReader.FromBuffer(args.CharacteristicValue);
        var incoming = new byte[reader.UnconsumedBufferLength];
        reader.ReadBytes(incoming);
        ParseNotification(incoming);
    }

    private void ParseNotification(byte[] incoming)
    {
        _receiveBuffer.AddRange(incoming);
        while (true)
        {
            var start = -1;
            for (var i = 0; i <= _receiveBuffer.Count - 3; i++)
            {
                if (_receiveBuffer[i] == 0xFE && _receiveBuffer[i + 1] == 0xDC && _receiveBuffer[i + 2] == 0xBA)
                { start = i; break; }
            }
            if (start < 0)
            {
                if (_receiveBuffer.Count > 2)
                    _receiveBuffer.RemoveRange(0, _receiveBuffer.Count - 2);
                return;
            }
            if (start > 0)
                _receiveBuffer.RemoveRange(0, start);
            if (_receiveBuffer.Count < 7)
                return;

            var flags = _receiveBuffer[3];
            var opcode = _receiveBuffer[4];
            var length = (_receiveBuffer[5] << 8) | _receiveBuffer[6];
            if (length > 4096)
            { _receiveBuffer.RemoveAt(0); continue; }
            var total = 8 + length;
            if (_receiveBuffer.Count < total)
                return;
            if (_receiveBuffer[total - 1] != 0xEF)
            { _receiveBuffer.RemoveAt(0); continue; }

            var parameters = _receiveBuffer.Skip(7).Take(length).ToArray();
            if ((flags & 0x80) != 0)
            {
                if ((flags & 0x40) != 0 && parameters.Length > 0)
                    _ = SendResponseAsync(opcode, parameters[0]);
                if (opcode == 0xFF && parameters.Length > 0)
                    ParseQcyItems(parameters.Skip(1).ToArray());
            }
            else if (parameters.Length >= 2 && parameters[0] == 0)
            {
                var payload = parameters.Skip(2).ToArray();
                if (opcode == 0xFF) ParseQcyItems(payload);
                else if (opcode == 0xC1) ParseJieliAttributes(payload);
            }
            _receiveBuffer.RemoveRange(0, total);
        }
    }

    private void ParseQcyItems(byte[] bytes)
    {
        var offset = bytes.Length >= 2 && bytes[0] == 0xFF ? 2 : 0;
        var limit = offset == 2 ? Math.Min(bytes.Length, 2 + bytes[1]) : bytes.Length;
        while (offset + 2 <= limit)
        {
            var item = bytes[offset];
            var size = bytes[offset + 1];
            if (offset + 2 + size > limit) break;
            var value = bytes.AsSpan(offset + 2, size);
            if (item == 0x17 && value.Length >= 3)
                Publish(_state with { NoiseMode = value[0], AncScene = value[1], AncStrength = value[2] });
            else if (item == 0x2F && value.Length > 0)
                UpdateBattery(value[0]);
            offset += 2 + size;
        }
    }

    private void ParseJieliAttributes(byte[] bytes)
    {
        var offset = 0;
        while (offset + 2 <= bytes.Length)
        {
            var length = bytes[offset];
            if (length < 2 || offset + 1 + length > bytes.Length) break;
            var type = bytes[offset + 1];
            var valueLength = length - 1;
            if (type == 0 && valueLength > 0) UpdateBattery(bytes[offset + 2]);
            else if (type == 1 && valueLength > 0)
            {
                var confirmedName = Encoding.UTF8.GetString(bytes, offset + 2, valueLength).Split('\0')[0].Trim();
                if (confirmedName.Length > 0)
                    Publish(_state with { DeviceName = confirmedName });
            }
            else if (type == 5 && valueLength > 0) Publish(_state with { GameMode = bytes[offset + 2] == 2 });
            else if (type == 2 && valueLength >= 3)
            {
                var mappings = _state.ButtonMappings is null ? new Dictionary<int, int>() : new Dictionary<int, int>(_state.ButtonMappings);
                for (var index = 0; index + 2 < valueLength; index += 3)
                {
                    var eventId = (bytes[offset + 2 + index] << 8) | bytes[offset + 3 + index];
                    var rawAction = bytes[offset + 4 + index];
                    var action = rawAction == 0x7F ? 0 : rawAction;
                    if (H3ButtonEventIds.Contains(eventId) && H3ButtonActions.Contains(action)) mappings[eventId] = action;
                }
                Publish(_state with { ButtonMappings = mappings });
            }
            offset += 1 + length;
        }
    }

    private void UpdateBattery(byte raw)
    {
        var level = raw & 0x7F;
        if (level is > 0 and <= 100)
            Publish(_state with { Battery = level, IsCharging = (raw & 0x80) != 0 });
    }

    private static bool LooksLikeQcy(string? name) =>
        !string.IsNullOrWhiteSpace(name) && (name.Contains("QCY", StringComparison.OrdinalIgnoreCase) || name.Contains("H3", StringComparison.OrdinalIgnoreCase));

    private void Publish(HeadphoneState next)
    {
        if (!next.ViaAndroidBridge && !string.IsNullOrWhiteSpace(CustomDisplayName))
            next = next with { DeviceName = CustomDisplayName };
        _state = next;
        StateChanged?.Invoke(next);
    }

    private static readonly HashSet<int> H3ButtonEventIds = [0x0501, 0x0301, 0x0701, 0x0702, 0x0703, 0x0704];
    private static readonly HashSet<int> H3ButtonActions = [0, 1, 2, 3, 4, 5, 6, 7, 11];

    private void StopWatcher()
    {
        if (_watcher is null) return;
        _watcher.Received -= OnAdvertisementReceived;
        _watcher.Stopped -= OnWatcherStopped;
        try { _watcher.Stop(); } catch { }
        _watcher = null;
    }

    private void ReleaseConnection()
    {
        if (_notifyCharacteristic is not null)
            _notifyCharacteristic.ValueChanged -= OnValueChanged;
        if (_device is not null)
            _device.ConnectionStatusChanged -= OnConnectionStatusChanged;
        _service?.Dispose();
        _device?.Dispose();
        _notifyCharacteristic = null;
        _writeCharacteristic = null;
        _service = null;
        _device = null;
    }

    public void Dispose()
    {
        if (_disposed) return;
        _disposed = true;
        _bridgeCancellation?.Cancel();
        _bridgeCancellation?.Dispose();
        _bridgeClient?.Dispose();
        _bridgeClient = null;
        _bridgeActive = false;
        _scanCancellation?.Cancel();
        _scanCancellation?.Dispose();
        StopWatcher();
        if (_connectedBluetoothWatcher is not null)
        {
            _connectedBluetoothWatcher.Added -= OnConnectedBluetoothDeviceAdded;
            _connectedBluetoothWatcher.Updated -= OnConnectedBluetoothDeviceUpdated;
            _connectedBluetoothWatcher.Removed -= OnConnectedBluetoothDeviceRemoved;
            try { _connectedBluetoothWatcher.Stop(); } catch { }
            _connectedBluetoothWatcher = null;
        }
        ReleaseConnection();
        _bridgeWriteGate.Dispose();
        _connectGate.Dispose();
        _writeGate.Dispose();
    }
}

internal static class QcyLanBridge
{
    public const int DiscoveryPort = 39870;
    public const int TcpPort = 39871;
    public const string Presence = "SONICFLOW_QCY_BRIDGE_V1";
    public const string PinSetting = "AndroidBridgePin";
}
