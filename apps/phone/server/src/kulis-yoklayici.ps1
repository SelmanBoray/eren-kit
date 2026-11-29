# Kulis PC yoklayicisi (KULIS-KAYNAKLAR.md 5.1). Servisin cocuk sureci olarak calisir:
#   powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File kulis-yoklayici.ps1 -AralikMs 5000 -EbeveynPid <pid>
# Her ornekte stdout'a tek satir JSON yazar (UTF-8, BOM yok). Diske HICBIR SEY yazmaz, aga cikmaz.
# Pencere basligi yalniz bu satirda, boru uzerinden servisin bellegine gider; kurallar orada uygulanir.
# Ebeveyn surec olunce ya da boru kirilinca kendiliginden cikar.
# Bu dosya ASCII'dir: Windows PowerShell 5.1 BOM'suz dosyayi ANSI okur. C# 5 sozdizimi (Add-Type, .NET Framework).
param(
  [int]$AralikMs = 5000,
  [int]$EbeveynPid = 0,
  [int]$Adet = 0
)
$ErrorActionPreference = 'Stop'

$kaynak = @'
using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Runtime.InteropServices;
using System.Text;

public static class ErenKulisYoklayici
{
    [StructLayout(LayoutKind.Sequential)]
    struct LASTINPUTINFO { public uint cbSize; public uint dwTime; }

    delegate bool EnumProc(IntPtr h, IntPtr l);

    [DllImport("user32.dll")] static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern int GetWindowTextW(IntPtr h, StringBuilder s, int n);
    [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern int GetClassNameW(IntPtr h, StringBuilder s, int n);
    [DllImport("user32.dll")] static extern bool GetLastInputInfo(ref LASTINPUTINFO l);
    [DllImport("user32.dll")] static extern bool EnumChildWindows(IntPtr h, EnumProc f, IntPtr l);
    [DllImport("kernel32.dll")] static extern IntPtr OpenProcess(uint erisim, bool miras, uint pid);
    [DllImport("kernel32.dll", CharSet = CharSet.Unicode)] static extern bool QueryFullProcessImageNameW(IntPtr h, uint bayrak, StringBuilder s, ref uint n);
    [DllImport("kernel32.dll")] static extern bool CloseHandle(IntPtr h);
    [DllImport("kernel32.dll")] static extern uint WaitForSingleObject(IntPtr h, uint ms);
    [DllImport("kernel32.dll")] static extern uint GetTickCount();
    [DllImport("kernel32.dll")] static extern IntPtr GetCurrentProcess();
    [DllImport("kernel32.dll")] static extern bool SetProcessWorkingSetSize(IntPtr h, IntPtr asgari, IntPtr azami);
    [DllImport("wtsapi32.dll")] static extern bool WTSQuerySessionInformationW(IntPtr sunucu, int oturum, int sinif, out IntPtr tampon, out int bayt);
    [DllImport("wtsapi32.dll")] static extern void WTSFreeMemory(IntPtr p);

    const uint SURECTEN_SINIRLI_BILGI = 0x1000; // PROCESS_QUERY_LIMITED_INFORMATION
    const uint ESZAMANLA = 0x00100000;          // SYNCHRONIZE
    const int WTS_OTURUM_BILGISI_EX = 25;       // WTSSessionInfoEx
    const string CERCEVE_SINIFI = "ApplicationFrameWindow";

    static readonly Dictionary<string, string> adlar = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);

    static string Baslik(IntPtr h)
    {
        StringBuilder s = new StringBuilder(1024);
        int n = GetWindowTextW(h, s, s.Capacity);
        return n > 0 ? s.ToString(0, n) : "";
    }

    static string Sinif(IntPtr h)
    {
        StringBuilder s = new StringBuilder(256);
        int n = GetClassNameW(h, s, s.Capacity);
        return n > 0 ? s.ToString(0, n) : "";
    }

    static string Yol(uint pid)
    {
        if (pid == 0) return "";
        IntPtr h = OpenProcess(SURECTEN_SINIRLI_BILGI, false, pid);
        if (h == IntPtr.Zero) return "";
        try
        {
            StringBuilder s = new StringBuilder(1024);
            uint n = (uint)s.Capacity;
            return QueryFullProcessImageNameW(h, 0, s, ref n) ? s.ToString(0, (int)n) : "";
        }
        finally { CloseHandle(h); }
    }

    // Yol okunamadiysa (korumali surec) yalniz ad: surec listesinden.
    static string SurecAdi(uint pid)
    {
        try { return Process.GetProcessById((int)pid).ProcessName + ".exe"; }
        catch (Exception) { return ""; }
    }

    // Dosyanin surum bilgisindeki aciklama (gorunen ad). Yol basina bir kez okunur.
    static string GorunenAd(string yol)
    {
        if (yol.Length == 0) return "";
        string ad;
        if (adlar.TryGetValue(yol, out ad)) return ad;
        try { ad = FileVersionInfo.GetVersionInfo(yol).FileDescription ?? ""; }
        catch (Exception) { ad = ""; }
        ad = ad.Trim();
        if (adlar.Count > 512) adlar.Clear();
        adlar[yol] = ad;
        return ad;
    }

    // Evrensel uygulama: cerceve penceresinin, baska surece ait ilk cocuk penceresi gercek uygulamadir.
    static uint CocukSureci(IntPtr cerceve, uint cercevePid)
    {
        uint bulunan = 0;
        EnumChildWindows(cerceve, delegate (IntPtr c, IntPtr l)
        {
            uint p;
            GetWindowThreadProcessId(c, out p);
            if (p != 0 && p != cercevePid) { bulunan = p; return false; }
            return true;
        }, IntPtr.Zero);
        return bulunan;
    }

    // 1: kilitli, 0: acik, -1: okunamadi. WTSINFOEXW: Level (0), dolgu (4), Level1 { SessionId (8),
    // SessionState (12), SessionFlags (16) }; SessionFlags 0 = kilitli, 1 = acik (Windows 8+).
    static int Kilit()
    {
        IntPtr tampon; int bayt;
        if (!WTSQuerySessionInformationW(IntPtr.Zero, -1, WTS_OTURUM_BILGISI_EX, out tampon, out bayt)) return -1;
        try
        {
            if (bayt < 20 || Marshal.ReadInt32(tampon, 0) != 1) return -1;
            int bayrak = Marshal.ReadInt32(tampon, 16);
            return bayrak == 0 ? 1 : (bayrak == 1 ? 0 : -1);
        }
        finally { WTSFreeMemory(tampon); }
    }

    static void Kacis(StringBuilder j, string s)
    {
        j.Append('"');
        foreach (char c in s)
        {
            if (c == '"') j.Append("\\\"");
            else if (c == '\\') j.Append("\\\\");
            else if (c < 0x20 || c == 0x2028 || c == 0x2029 || (c >= 0xD800 && c <= 0xDFFF)) j.Append("\\u").Append(((int)c).ToString("x4"));
            else j.Append(c);
        }
        j.Append('"');
    }

    public static string Ornekle()
    {
        IntPtr h = GetForegroundWindow();
        uint pid = 0;
        string yol = "", exe = "", baslik = "";
        bool cerceve = false, cozuldu = false;
        if (h != IntPtr.Zero)
        {
            GetWindowThreadProcessId(h, out pid);
            baslik = Baslik(h);
            if (Sinif(h) == CERCEVE_SINIFI)
            {
                cerceve = true;
                uint cocuk = CocukSureci(h, pid);
                // Uygulama acilirken cocuk pencere cerceveye biraz sonra baglanir (olculdu: ilk ornekte yoktu).
                for (int deneme = 0; cocuk == 0 && deneme < 2; deneme++)
                {
                    System.Threading.Thread.Sleep(200);
                    cocuk = CocukSureci(h, pid);
                }
                if (cocuk != 0) { cozuldu = true; pid = cocuk; }
            }
            yol = Yol(pid);
            exe = yol.Length > 0 ? Path.GetFileName(yol) : SurecAdi(pid);
        }
        LASTINPUTINFO l = new LASTINPUTINFO();
        l.cbSize = (uint)Marshal.SizeOf(typeof(LASTINPUTINFO));
        long bosta = -1;
        if (GetLastInputInfo(ref l)) bosta = unchecked(GetTickCount() - l.dwTime);
        int kilit = Kilit();

        StringBuilder j = new StringBuilder(512);
        j.Append("{\"v\":1,\"pencere\":").Append(h != IntPtr.Zero ? "true" : "false");
        j.Append(",\"pid\":").Append(pid);
        j.Append(",\"exe\":"); Kacis(j, exe);
        j.Append(",\"yol\":"); Kacis(j, yol);
        j.Append(",\"ad\":"); Kacis(j, GorunenAd(yol));
        j.Append(",\"baslik\":"); Kacis(j, baslik);
        j.Append(",\"bosta_ms\":").Append(bosta);
        j.Append(",\"kilit\":").Append(kilit < 0 ? "null" : (kilit == 1 ? "true" : "false"));
        j.Append(",\"cerceve\":").Append(cerceve ? "true" : "false");
        j.Append(",\"cozuldu\":").Append(cozuldu ? "true" : "false");
        j.Append('}');
        return j.ToString();
    }

    // Baslangictaki derleme ve PowerShell motoru sayfalari bir daha kullanilmaz: calisma kumesi bir kez
    // kirpilir, isletim sistemi soguk sayfalari fiziksel bellekten cikarir.
    static void CalismaKumesiniKirp()
    {
        try
        {
            GC.Collect();
            GC.WaitForPendingFinalizers();
            SetProcessWorkingSetSize(GetCurrentProcess(), (IntPtr)(-1), (IntPtr)(-1));
        }
        catch (Exception) { }
    }

    // adet > 0 ise o kadar ornekten sonra doner (deney ve sinama icin); 0 ise ebeveyn olene dek surer.
    public static void Calis(int aralikMs, int ebeveynPid, int adet)
    {
        Stream cikti = Console.OpenStandardOutput();
        IntPtr ebeveyn = ebeveynPid > 0 ? OpenProcess(ESZAMANLA, false, (uint)ebeveynPid) : IntPtr.Zero;
        if (ebeveynPid > 0 && ebeveyn == IntPtr.Zero) return;
        int yazilan = 0;
        while (true)
        {
            string s;
            try { s = Ornekle(); }
            catch (Exception) { s = "{\"v\":1,\"hata\":true}"; }
            byte[] b = Encoding.UTF8.GetBytes(s + "\n");
            cikti.Write(b, 0, b.Length); // boru kirildiysa atar, surec biter
            cikti.Flush();
            yazilan++;
            if (adet > 0 && yazilan >= adet) return;
            if (yazilan == 2) CalismaKumesiniKirp();
            if (ebeveyn != IntPtr.Zero)
            {
                if (WaitForSingleObject(ebeveyn, (uint)aralikMs) == 0) return; // ebeveyn cikti
            }
            else System.Threading.Thread.Sleep(aralikMs);
        }
    }
}
'@

Add-Type -TypeDefinition $kaynak -Language CSharp
[ErenKulisYoklayici]::Calis($AralikMs, $EbeveynPid, $Adet)
