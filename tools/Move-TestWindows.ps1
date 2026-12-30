param([int]$Minutes = 30)
$project = Split-Path $PSScriptRoot -Parent
$folders = '^' + [regex]::Escape($project) + '\\run-(smoke|shaders)[^\\]*\\?$'
Add-Type -AssemblyName System.Windows.Forms
Add-Type @"
using System;
using System.Runtime.InteropServices;
public static class TestWindows {
    public struct RECT { public int Left, Top, Right, Bottom; }
    [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr window, out RECT rect);
    [DllImport("user32.dll")] public static extern bool SetWindowPos(IntPtr window, IntPtr after, int x, int y, int width, int height, uint flags);
    [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr window);
    [StructLayout(LayoutKind.Sequential)] struct BasicInformation { public IntPtr ExitStatus, Peb, Affinity, Priority, Id, Parent; }
    [DllImport("ntdll.dll")] static extern int NtQueryInformationProcess(IntPtr process, int kind, ref BasicInformation information, int size, out int written);
    [DllImport("kernel32.dll")] static extern IntPtr OpenProcess(uint access, bool inherit, int id);
    [DllImport("kernel32.dll")] static extern bool ReadProcessMemory(IntPtr process, IntPtr address, byte[] buffer, int size, out IntPtr read);
    [DllImport("kernel32.dll")] static extern bool CloseHandle(IntPtr handle);
    /** The working folder of a 64-bit process, from its process parameters (PEB + 0x20, then CurrentDirectory at 0x38). */
    public static string Folder(int id) {
        IntPtr process = OpenProcess(0x0410, false, id); // PROCESS_QUERY_INFORMATION | PROCESS_VM_READ
        if (process == IntPtr.Zero) return null;
        try {
            var information = new BasicInformation();
            int written;
            if (NtQueryInformationProcess(process, 0, ref information, Marshal.SizeOf(information), out written) != 0) return null;
            byte[] pointer = Read(process, information.Peb + 0x20, 8);
            if (pointer == null) return null;
            byte[] folder = Read(process, (IntPtr)BitConverter.ToInt64(pointer, 0) + 0x38, 16);
            if (folder == null) return null;
            byte[] text = Read(process, (IntPtr)BitConverter.ToInt64(folder, 8), BitConverter.ToUInt16(folder, 0));
            return text == null ? null : System.Text.Encoding.Unicode.GetString(text);
        } finally { CloseHandle(process); }
    }
    static byte[] Read(IntPtr process, IntPtr address, int size) {
        var buffer = new byte[size];
        IntPtr read;
        return ReadProcessMemory(process, address, buffer, size, out read) ? buffer : null;
    }
}
"@
$screen = [System.Windows.Forms.Screen]::AllScreens | Where-Object { -not $_.Primary } | Select-Object -First 1
$end = (Get-Date).AddMinutes($Minutes)
if (-not $screen) {
    "no second monitor: keeping test games behind other windows"
    $lastUser = [TestWindows]::GetForegroundWindow()
    $known = @{}
    while ((Get-Date) -lt $end) {
        $tests = @{}
        foreach ($game in Get-Process -Name java, javaw -ErrorAction SilentlyContinue) {
            if ($game.MainWindowHandle -eq [IntPtr]::Zero) { continue }
            if (-not $known.ContainsKey($game.Id)) { $known[$game.Id] = [TestWindows]::Folder($game.Id) }
            if (-not $known[$game.Id] -or $known[$game.Id] -notmatch $folders) { continue }
            $tests[[int64]$game.MainWindowHandle] = $true
            [void][TestWindows]::SetWindowPos($game.MainWindowHandle, [IntPtr]1, 0, 0, 0, 0, 0x0001 -bor 0x0002 -bor 0x0010)
        }
        $front = [TestWindows]::GetForegroundWindow()
        if ($tests.ContainsKey([int64]$front)) { if ($lastUser -ne [IntPtr]::Zero) { [void][TestWindows]::SetForegroundWindow($lastUser) } }
        elseif ($front -ne [IntPtr]::Zero) { $lastUser = $front }
        Start-Sleep -Milliseconds 400
    }
    return
}
$area = $screen.WorkingArea
"second monitor: $($area.Width) x $($area.Height) at $($area.Left),$($area.Top)"
while ((Get-Date) -lt $end) {
    foreach ($game in Get-Process -Name java, javaw -ErrorAction SilentlyContinue) {
        if ($game.MainWindowHandle -eq [IntPtr]::Zero) { continue }
        $folder = [TestWindows]::Folder($game.Id)
        if (-not $folder -or $folder -notmatch $folders) { continue }
        $rect = New-Object TestWindows+RECT
        [void][TestWindows]::GetWindowRect($game.MainWindowHandle, [ref]$rect)
        if ($rect.Left -ge $area.Left -and $rect.Left -lt $area.Right -and $rect.Top -ge $area.Top -and $rect.Top -lt $area.Bottom) { continue }
        [void][TestWindows]::SetWindowPos($game.MainWindowHandle, [IntPtr]::Zero, $area.Left + 10, $area.Top + 10, 0, 0, 0x0001 -bor 0x0004 -bor 0x0010)
        "$(Get-Date -Format HH:mm:ss) moved the game window of process $($game.Id) ($(Split-Path $folder -Leaf))"
    }
    Start-Sleep -Milliseconds 1000
}
