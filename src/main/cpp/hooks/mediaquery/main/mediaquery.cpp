#include "mediaquery.hpp"

#ifdef _WIN32
#define WIN32_LEAN_AND_MEAN
#define NOMINMAX
#include <windows.h>
#include <winuser.h>
#include <winhttp.h>
#include <shobjidl.h>
#include <shlobj.h>
#include <knownfolders.h>
#include <tlhelp32.h>
#include <algorithm>
#include <cctype>
#include <cstring>
#include <cwctype>
#include <string>
#include <vector>

namespace ravex {

static std::wstring utf8ToWide(const std::string& s) {
    if (s.empty()) return {};
    int len = MultiByteToWideChar(CP_UTF8, 0, s.data(), (int)s.size(), nullptr, 0);
    if (len <= 0) return {};
    std::wstring out(len, L'\0');
    MultiByteToWideChar(CP_UTF8, 0, s.data(), (int)s.size(), out.data(), len);
    return out;
}

static std::string wideToUtf8(const wchar_t* ws) {
    if (!ws || !*ws) return {};
    int len = WideCharToMultiByte(CP_UTF8, 0, ws, -1, nullptr, 0, nullptr, nullptr);
    if (len <= 1) return {};
    std::string out(len - 1, '\0');
    WideCharToMultiByte(CP_UTF8, 0, ws, -1, out.data(), len, nullptr, nullptr);
    return out;
}

static std::wstring toLowerWide(std::wstring s) {
    for (wchar_t& c : s) c = (wchar_t)std::towlower(c);
    return s;
}

static std::string getProcessFullPathUtf8(HWND hwnd) {
    DWORD pid = 0;
    GetWindowThreadProcessId(hwnd, &pid);
    if (!pid) return {};
    HANDLE proc = OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, FALSE, pid);
    if (!proc) return {};
    wchar_t path[1024];
    DWORD size = 1024;
    std::string out;
    if (QueryFullProcessImageNameW(proc, 0, path, &size)) {
        out = wideToUtf8(path);
    }
    CloseHandle(proc);
    return out;
}

static std::string prettyAppNameFromExe(const std::string& exe) {
    if (exe == "msedge.exe") return "Edge";
    if (exe == "chrome.exe") return "Chrome";
    if (exe == "firefox.exe") return "Firefox";
    if (exe == "brave.exe") return "Brave";
    if (exe == "opera.exe") return "Opera";
    if (exe == "vivaldi.exe") return "Vivaldi";
    if (exe == "spotify.exe") return "Spotify";
    if (exe == "vlc.exe") return "VLC";
    if (exe == "aimp.exe") return "AIMP";
    if (exe == "musicbee.exe") return "MusicBee";
    if (exe == "foobar2000.exe") return "foobar2000";
    if (exe == "winamp.exe") return "Winamp";
    std::string stem = exe;
    if (stem.size() > 4 && stem.compare(stem.size() - 4, 4, ".exe") == 0) {
        stem.erase(stem.size() - 4);
    }
    if (!stem.empty()) {
        stem[0] = (char)std::toupper((unsigned char)stem[0]);
    }
    return stem;
}

static std::string getWindowTitle(HWND hwnd) {
    int len = GetWindowTextLengthW(hwnd);
    if (len <= 0) return {};
    std::vector<wchar_t> buf(len + 1);
    GetWindowTextW(hwnd, buf.data(), len + 1);
    int size = WideCharToMultiByte(CP_UTF8, 0, buf.data(), -1, nullptr, 0, nullptr, nullptr);
    if (size <= 0) return {};
    std::string out(size - 1, '\0');
    WideCharToMultiByte(CP_UTF8, 0, buf.data(), -1, out.data(), size, nullptr, nullptr);
    return out;
}

static std::string getProcessExe(HWND hwnd) {
    DWORD pid = 0;
    GetWindowThreadProcessId(hwnd, &pid);
    if (!pid) return {};
    HANDLE proc = OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, FALSE, pid);
    if (!proc) return {};
    char path[MAX_PATH];
    DWORD size = MAX_PATH;
    std::string exe;
    if (QueryFullProcessImageNameA(proc, 0, path, &size)) {
        exe = path;
        size_t sep = exe.find_last_of("\\/");
        if (sep != std::string::npos) exe = exe.substr(sep + 1);
        for (char& c : exe) c = std::tolower((unsigned char)c);
    }
    CloseHandle(proc);
    return exe;
}

static std::string stripBrowserSuffix(std::string title) {
    static const char* suffixes[] = {
        " - Brave", " - Google Chrome", " - Mozilla Firefox",
        " - Microsoft Edge", " - Opera", " - Vivaldi", nullptr
    };
    for (int i = 0; suffixes[i]; i++) {
        std::string s = suffixes[i];
        if (title.size() > s.size() && title.compare(title.size() - s.size(), s.size(), s) == 0) {
            title.erase(title.size() - s.size());
            break;
        }
    }
    return title;
}

static std::string toLowerCopy(std::string s) {
    for (char& c : s) c = std::tolower((unsigned char)c);
    return s;
}

static bool isBareServiceName(const std::string& title) {
    static const char* names[] = {
        "youtube", "soundcloud", "youtube music", "spotify",
        "deezer", "bandcamp", "pandora", "tidal", "new tab", nullptr
    };
    std::string lower = toLowerCopy(title);
    for (int i = 0; names[i]; i++) {
        if (lower == names[i]) return true;
    }
    return false;
}

static bool hasMediaSuffix(const std::string& title) {
    std::string lower = toLowerCopy(title);
    static const char* services[] = {
        "soundcloud", "youtube", "yandex", "deezer", "bandcamp",
        "pandora", "tidal", "apple music", "amazon music", "mixcloud",
        "beatport", "audiomack", "spotify", "vk ", "mymusic", nullptr
    };
    for (int i = 0; services[i]; i++) {
        if (lower.find(services[i]) != std::string::npos) return true;
    }
    return false;
}

static bool isAllowedMediaSource(const std::string& exe, const std::string& title) {
    if (exe == "spotify.exe" || exe == "vlc.exe" || exe == "wmplayer.exe" ||
        exe == "aimp.exe" || exe == "musicbee.exe" || exe == "foobar2000.exe" ||
        exe == "winamp.exe") {
        return true;
    }
    if (exe == "chrome.exe" || exe == "msedge.exe" || exe == "firefox.exe" ||
        exe == "opera.exe" || exe == "brave.exe" || exe == "vivaldi.exe") {
        std::string clean = stripBrowserSuffix(title);
        if (clean.empty() || isBareServiceName(clean)) return false;
        return hasMediaSuffix(clean);
    }
    return false;
}

static void splitBrowserTitle(const std::string& rawTitle, std::string& artist, std::string& title) {
    std::string clean = stripBrowserSuffix(rawTitle);
    size_t pipe = clean.find(" | Listen");
    if (pipe != std::string::npos) clean = clean.substr(0, pipe);
    pipe = clean.find(" | SoundCloud");
    if (pipe != std::string::npos) clean = clean.substr(0, pipe);
    const std::string streamPrefix = "Stream ";
    if (clean.compare(0, streamPrefix.size(), streamPrefix) == 0) {
        clean = clean.substr(streamPrefix.size());
    }
    size_t by = clean.rfind(" by ");
    if (by != std::string::npos) {
        title = clean.substr(0, by);
        artist = clean.substr(by + 4);
        return;
    }
    size_t sep = clean.find(" - ");
    if (sep != std::string::npos) {
        artist = clean.substr(0, sep);
        title = clean.substr(sep + 3);
        return;
    }
    title = clean;
    artist.clear();
}

MediaInfo queryNowPlaying() {
    MediaInfo info{};
    info.valid = false;

    HWND hwnd = nullptr;
    while ((hwnd = FindWindowExA(nullptr, hwnd, "Chrome_WidgetWin_0", nullptr)) != nullptr) {
        if (IsWindowVisible(hwnd)) {
            std::string title = getWindowTitle(hwnd);
            std::string exe = getProcessExe(hwnd);
            if (!title.empty() && title != "Spotify" && title != "Spotify Free" && title != "Spotify Premium" &&
                isAllowedMediaSource(exe, title)) {
                std::string clean = stripBrowserSuffix(title);
                if (clean.empty() || isBareServiceName(clean)) continue;
                splitBrowserTitle(title, info.artist, info.title);
                if (info.title.empty()) continue;
                info.appName = prettyAppNameFromExe(exe);
                info.appId = getProcessFullPathUtf8(hwnd);
                info.status = "Playing";
                info.valid = true;
                return info;
            }
        }
    }

    const char* targets[] = {
        "Spotify",
        "Spotify Premium",
        "Google Play Music",
        "YouTube Music",
        nullptr
    };
    for (int i = 0; targets[i]; i++) {
        HWND h = FindWindowA(nullptr, targets[i]);
        if (h && IsWindowVisible(h)) {
            std::string exe = getProcessExe(h);
            info.title = getWindowTitle(h);
            info.appName = prettyAppNameFromExe(exe);
            info.appId = getProcessFullPathUtf8(h);
            info.status = "Paused";
            info.valid = true;
            return info;
        }
    }

    HWND browserHwnd = nullptr;
    while ((browserHwnd = FindWindowExA(nullptr, browserHwnd, "Chrome_WidgetWin_1", nullptr)) != nullptr) {
        if (IsWindowVisible(browserHwnd)) {
            std::string t = getWindowTitle(browserHwnd);
            std::string clean = stripBrowserSuffix(t);
            if (!clean.empty() && !isBareServiceName(clean) && hasMediaSuffix(clean)) {
                splitBrowserTitle(t, info.artist, info.title);
                if (info.title.empty()) continue;
                std::string exe = getProcessExe(browserHwnd);
                info.appName = prettyAppNameFromExe(exe);
                info.appId = getProcessFullPathUtf8(browserHwnd);
                info.status = "Playing";
                info.valid = true;
                return info;
            }
        }
    }

    return info;
}

std::vector<uint8_t> downloadArt(const std::string& url) {
    if (url.empty()) return {};
    HINTERNET sess = WinHttpOpen(L"RaveX/1.0", WINHTTP_ACCESS_TYPE_DEFAULT_PROXY, nullptr, nullptr, 0);
    if (!sess) return {};
    URL_COMPONENTS uc = { sizeof(uc) };
    uc.dwHostNameLength = 1;
    uc.dwUrlPathLength = 1;
    WinHttpCrackUrl(std::wstring(url.begin(), url.end()).c_str(), 0, 0, &uc);
    std::wstring host(uc.lpszHostName, uc.dwHostNameLength);
    std::wstring path(uc.lpszUrlPath, uc.dwUrlPathLength);
    HINTERNET conn = WinHttpConnect(sess, host.c_str(), uc.nPort, 0);
    if (!conn) { WinHttpCloseHandle(sess); return {}; }
    HINTERNET req = WinHttpOpenRequest(conn, L"GET", path.c_str(), nullptr, nullptr, nullptr, uc.nScheme == 2 ? WINHTTP_FLAG_SECURE : 0);
    if (!req) { WinHttpCloseHandle(conn); WinHttpCloseHandle(sess); return {}; }
    std::vector<uint8_t> result;
    if (WinHttpSendRequest(req, WINHTTP_NO_ADDITIONAL_HEADERS, 0, nullptr, 0, 0, 0) && WinHttpReceiveResponse(req, nullptr)) {
        uint8_t buf[8192];
        DWORD read = 0;
        while (WinHttpReadData(req, buf, sizeof(buf), &read) && read > 0) {
            result.insert(result.end(), buf, buf + read);
        }
    }
    WinHttpCloseHandle(req); WinHttpCloseHandle(conn); WinHttpCloseHandle(sess);
    return result;
}

struct ScopedComInit {
    bool shouldUninit = false;
    ScopedComInit() {
        HRESULT hr = CoInitializeEx(nullptr, COINIT_APARTMENTTHREADED | COINIT_DISABLE_OLE1DDE);
        if (SUCCEEDED(hr)) {
            shouldUninit = true;
        }
    }
    ~ScopedComInit() {
        if (shouldUninit) {
            CoUninitialize();
        }
    }
};

static std::vector<uint8_t> packRgba(int w, int h, const std::vector<uint8_t>& rgba) {
    if (w <= 0 || h <= 0 || rgba.size() != (size_t)w * (size_t)h * 4u) return {};
    std::vector<uint8_t> out(8 + rgba.size());
    uint32_t uw = (uint32_t)w;
    uint32_t uh = (uint32_t)h;
    std::memcpy(out.data(), &uw, 4);
    std::memcpy(out.data() + 4, &uh, 4);
    std::memcpy(out.data() + 8, rgba.data(), rgba.size());
    return out;
}

static std::vector<uint8_t> hbitmapToRgba(HBITMAP hBmp) {
    if (!hBmp) return {};
    BITMAP bm{};
    if (!GetObjectW(hBmp, sizeof(bm), &bm)) return {};
    int w = bm.bmWidth;
    int h = bm.bmHeight < 0 ? -bm.bmHeight : bm.bmHeight;
    if (w <= 0 || h <= 0 || w > 512 || h > 512) return {};

    BITMAPINFO bmi{};
    bmi.bmiHeader.biSize = sizeof(BITMAPINFOHEADER);
    bmi.bmiHeader.biWidth = w;
    bmi.bmiHeader.biHeight = -h;
    bmi.bmiHeader.biPlanes = 1;
    bmi.bmiHeader.biBitCount = 32;
    bmi.bmiHeader.biCompression = BI_RGB;

    std::vector<uint8_t> bgra((size_t)w * (size_t)h * 4u, 0);
    HDC hdc = GetDC(nullptr);
    if (!hdc) return {};
    int rows = GetDIBits(hdc, hBmp, 0, (UINT)h, bgra.data(), &bmi, DIB_RGB_COLORS);
    ReleaseDC(nullptr, hdc);
    if (rows == 0) return {};

    bool anyAlpha = false;
    bool anyColor = false;
    bool premul = true;
    const size_t pxCount = (size_t)w * (size_t)h;
    for (size_t i = 0; i < pxCount; i++) {
        uint8_t b = bgra[i * 4 + 0];
        uint8_t g = bgra[i * 4 + 1];
        uint8_t r = bgra[i * 4 + 2];
        uint8_t a = bgra[i * 4 + 3];
        if (a > 0) anyAlpha = true;
        if (r > 0 || g > 0 || b > 0) anyColor = true;
        if (r > a || g > a || b > a) premul = false;
    }
    if (!anyAlpha && !anyColor) return {};

    std::vector<uint8_t> rgba(pxCount * 4u);
    for (size_t i = 0; i < pxCount; i++) {
        uint8_t b = bgra[i * 4 + 0];
        uint8_t g = bgra[i * 4 + 1];
        uint8_t r = bgra[i * 4 + 2];
        uint8_t a = anyAlpha ? bgra[i * 4 + 3] : 255;
        if (anyAlpha && premul && a > 0 && a < 255) {
            r = (uint8_t)std::min(255, ((int)r * 255 + (int)a / 2) / (int)a);
            g = (uint8_t)std::min(255, ((int)g * 255 + (int)a / 2) / (int)a);
            b = (uint8_t)std::min(255, ((int)b * 255 + (int)a / 2) / (int)a);
        }
        rgba[i * 4 + 0] = r;
        rgba[i * 4 + 1] = g;
        rgba[i * 4 + 2] = b;
        rgba[i * 4 + 3] = a;
    }
    return packRgba(w, h, rgba);
}

static std::vector<uint8_t> hiconToRgba(HICON hIcon, int size) {
    if (!hIcon || size <= 0 || size > 256) return {};
    HDC screenDc = GetDC(nullptr);
    if (!screenDc) return {};
    HDC memDc = CreateCompatibleDC(screenDc);
    if (!memDc) {
        ReleaseDC(nullptr, screenDc);
        return {};
    }

    BITMAPINFO bmi{};
    bmi.bmiHeader.biSize = sizeof(BITMAPINFOHEADER);
    bmi.bmiHeader.biWidth = size;
    bmi.bmiHeader.biHeight = -size;
    bmi.bmiHeader.biPlanes = 1;
    bmi.bmiHeader.biBitCount = 32;
    bmi.bmiHeader.biCompression = BI_RGB;

    void* bitsBlack = nullptr;
    HBITMAP bmpBlack = CreateDIBSection(memDc, &bmi, DIB_RGB_COLORS, &bitsBlack, nullptr, 0);
    if (!bmpBlack || !bitsBlack) {
        if (bmpBlack) DeleteObject(bmpBlack);
        DeleteDC(memDc);
        ReleaseDC(nullptr, screenDc);
        return {};
    }

    const size_t pxCount = (size_t)size * (size_t)size;
    std::memset(bitsBlack, 0, pxCount * 4u);
    HGDIOBJ oldObj = SelectObject(memDc, bmpBlack);
    DrawIconEx(memDc, 0, 0, hIcon, size, size, 0, nullptr, DI_NORMAL);
    GdiFlush();

    const uint8_t* pB = static_cast<const uint8_t*>(bitsBlack);
    bool anyAlpha = false;
    bool anyColor = false;
    bool premul = true;
    for (size_t i = 0; i < pxCount; i++) {
        uint8_t b = pB[i * 4 + 0];
        uint8_t g = pB[i * 4 + 1];
        uint8_t r = pB[i * 4 + 2];
        uint8_t a = pB[i * 4 + 3];
        if (a > 0) anyAlpha = true;
        if (r > 0 || g > 0 || b > 0) anyColor = true;
        if (r > a || g > a || b > a) premul = false;
    }

    std::vector<uint8_t> result;
    if (anyAlpha) {
        std::vector<uint8_t> rgba(pxCount * 4u);
        for (size_t i = 0; i < pxCount; i++) {
            uint8_t b = pB[i * 4 + 0];
            uint8_t g = pB[i * 4 + 1];
            uint8_t r = pB[i * 4 + 2];
            uint8_t a = pB[i * 4 + 3];
            if (premul && a > 0 && a < 255) {
                r = (uint8_t)std::min(255, ((int)r * 255 + (int)a / 2) / (int)a);
                g = (uint8_t)std::min(255, ((int)g * 255 + (int)a / 2) / (int)a);
                b = (uint8_t)std::min(255, ((int)b * 255 + (int)a / 2) / (int)a);
            }
            rgba[i * 4 + 0] = r;
            rgba[i * 4 + 1] = g;
            rgba[i * 4 + 2] = b;
            rgba[i * 4 + 3] = a;
        }
        result = packRgba(size, size, rgba);
    } else if (anyColor) {
        // Legacy masked icon with alpha=0: render on white to recover exact alpha mask
        void* bitsWhite = nullptr;
        HBITMAP bmpWhite = CreateDIBSection(memDc, &bmi, DIB_RGB_COLORS, &bitsWhite, nullptr, 0);
        if (bmpWhite && bitsWhite) {
            std::memset(bitsWhite, 0xFF, pxCount * 4u);
            SelectObject(memDc, bmpWhite);
            DrawIconEx(memDc, 0, 0, hIcon, size, size, 0, nullptr, DI_NORMAL);
            GdiFlush();
            const uint8_t* pW = static_cast<const uint8_t*>(bitsWhite);
            std::vector<uint8_t> rgba(pxCount * 4u);
            for (size_t i = 0; i < pxCount; i++) {
                int ar = 255 - std::max(0, (int)pW[i * 4 + 2] - (int)pB[i * 4 + 2]);
                int ag = 255 - std::max(0, (int)pW[i * 4 + 1] - (int)pB[i * 4 + 1]);
                int ab = 255 - std::max(0, (int)pW[i * 4 + 0] - (int)pB[i * 4 + 0]);
                int a = std::max({0, std::min(255, (ar + ag + ab) / 3)});
                uint8_t r = pB[i * 4 + 2];
                uint8_t g = pB[i * 4 + 1];
                uint8_t b = pB[i * 4 + 0];
                if (a > 0 && a < 255) {
                    r = (uint8_t)std::min(255, ((int)r * 255 + a / 2) / a);
                    g = (uint8_t)std::min(255, ((int)g * 255 + a / 2) / a);
                    b = (uint8_t)std::min(255, ((int)b * 255 + a / 2) / a);
                }
                rgba[i * 4 + 0] = r;
                rgba[i * 4 + 1] = g;
                rgba[i * 4 + 2] = b;
                rgba[i * 4 + 3] = (uint8_t)a;
            }
            result = packRgba(size, size, rgba);
            SelectObject(memDc, oldObj);
            DeleteObject(bmpWhite);
        }
    }

    SelectObject(memDc, oldObj);
    DeleteObject(bmpBlack);
    DeleteDC(memDc);
    ReleaseDC(nullptr, screenDc);
    return result;
}

static std::vector<uint8_t> extractFromFactory(IShellItemImageFactory* factory, int size) {
    if (!factory) return {};
    SIZE sz{ size, size };
    HBITMAP hBmp = nullptr;
    HRESULT hr = factory->GetImage(sz, SIIGBF_ICONONLY | SIIGBF_BIGGERSIZEOK, &hBmp);
    if (FAILED(hr) || !hBmp) {
        hBmp = nullptr;
        hr = factory->GetImage(sz, SIIGBF_BIGGERSIZEOK, &hBmp);
    }
    if (FAILED(hr) || !hBmp) return {};
    auto out = hbitmapToRgba(hBmp);
    DeleteObject(hBmp);
    return out;
}

static std::vector<uint8_t> tryAppsFolderIcon(const std::wstring& aumid, int size) {
    if (aumid.empty()) return {};
    IShellItemImageFactory* factory = nullptr;
    HRESULT hr = SHCreateItemInKnownFolder(FOLDERID_AppsFolder, 0, aumid.c_str(), IID_PPV_ARGS(&factory));
    if (FAILED(hr) || !factory) return {};
    auto out = extractFromFactory(factory, size);
    factory->Release();
    return out;
}

static std::vector<uint8_t> tryFilePathIcon(const std::wstring& path, int size) {
    if (path.empty()) return {};
    DWORD attrs = GetFileAttributesW(path.c_str());
    if (attrs == INVALID_FILE_ATTRIBUTES || (attrs & FILE_ATTRIBUTE_DIRECTORY)) return {};

    IShellItemImageFactory* factory = nullptr;
    HRESULT hr = SHCreateItemFromParsingName(path.c_str(), nullptr, IID_PPV_ARGS(&factory));
    if (SUCCEEDED(hr) && factory) {
        auto out = extractFromFactory(factory, size);
        factory->Release();
        if (!out.empty()) return out;
    }

    HICON hIcon = nullptr;
    UINT iconId = 0;
    if (PrivateExtractIconsW(path.c_str(), 0, size, size, &hIcon, &iconId, 1, LR_DEFAULTCOLOR) > 0 && hIcon) {
        auto out = hiconToRgba(hIcon, size);
        DestroyIcon(hIcon);
        if (!out.empty()) return out;
    }
    return {};
}

static std::wstring findRunningProcessExe(const std::wstring& needleLower) {
    if (needleLower.empty()) return {};
    std::wstring targetExe = needleLower;
    if (targetExe.size() < 4 || targetExe.compare(targetExe.size() - 4, 4, L".exe") != 0) {
        targetExe += L".exe";
    }
    std::wstring targetStem = targetExe.substr(0, targetExe.size() - 4);

    HANDLE snap = CreateToolhelp32Snapshot(TH32CS_SNAPPROCESS, 0);
    if (snap == INVALID_HANDLE_VALUE) return {};

    PROCESSENTRY32W pe{};
    pe.dwSize = sizeof(pe);
    std::wstring fallbackPath;

    if (Process32FirstW(snap, &pe)) {
        do {
            std::wstring exeLower = toLowerWide(pe.szExeFile);
            bool exact = (exeLower == targetExe);
            bool partial = (!exact && targetStem.size() >= 4 && exeLower.find(targetStem) != std::wstring::npos);
            if (!exact && !partial) continue;

            HANDLE proc = OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION, FALSE, pe.th32ProcessID);
            if (!proc) continue;
            wchar_t pathBuf[1024];
            DWORD sz = 1024;
            if (QueryFullProcessImageNameW(proc, 0, pathBuf, &sz) && sz > 0) {
                std::wstring full(pathBuf, sz);
                CloseHandle(proc);
                if (exact) {
                    CloseHandle(snap);
                    return full;
                }
                if (fallbackPath.empty()) fallbackPath = full;
            } else {
                CloseHandle(proc);
            }
        } while (Process32NextW(snap, &pe));
    }
    CloseHandle(snap);
    return fallbackPath;
}

static std::wstring findAppPathInRegistry(const std::wstring& stemLower) {
    if (stemLower.empty()) return {};
    std::wstring exeName = stemLower;
    if (exeName.size() < 4 || exeName.compare(exeName.size() - 4, 4, L".exe") != 0) {
        exeName += L".exe";
    }
    std::wstring subKey = L"SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\App Paths\\" + exeName;
    HKEY roots[] = { HKEY_CURRENT_USER, HKEY_LOCAL_MACHINE };
    for (HKEY root : roots) {
        HKEY hKey = nullptr;
        if (RegOpenKeyExW(root, subKey.c_str(), 0, KEY_READ, &hKey) == ERROR_SUCCESS) {
            wchar_t buf[1024];
            DWORD bufSize = sizeof(buf);
            DWORD type = 0;
            if (RegQueryValueExW(hKey, nullptr, nullptr, &type, reinterpret_cast<LPBYTE>(buf), &bufSize) == ERROR_SUCCESS
                && (type == REG_SZ || type == REG_EXPAND_SZ)) {
                RegCloseKey(hKey);
                std::wstring val(buf);
                if (val.size() >= 2 && val.front() == L'"' && val.back() == L'"') {
                    val = val.substr(1, val.size() - 2);
                }
                if (type == REG_EXPAND_SZ) {
                    wchar_t expanded[1024];
                    if (ExpandEnvironmentStringsW(val.c_str(), expanded, 1024) > 0) {
                        val = expanded;
                    }
                }
                if (!val.empty() && GetFileAttributesW(val.c_str()) != INVALID_FILE_ATTRIBUTES) {
                    return val;
                }
            } else {
                RegCloseKey(hKey);
            }
        }
    }
    return {};
}

static std::wstring stripExeSuffixW(const std::wstring& s) {
    std::wstring lower = toLowerWide(s);
    if (lower.size() > 4 && lower.compare(lower.size() - 4, 4, L".exe") == 0) {
        return s.substr(0, s.size() - 4);
    }
    return s;
}

std::vector<uint8_t> extractAppIconRgba(const std::string& rawAppId, const std::string& appHint, int size) {
    if (size <= 0) size = 64;
    ScopedComInit com;

    std::wstring rawW = utf8ToWide(rawAppId);
    std::wstring hintW = utf8ToWide(appHint);

    // 1. Direct file path (e.g. from native window query)
    if (!rawW.empty() && (rawW.find(L'\\') != std::wstring::npos || rawW.find(L'/') != std::wstring::npos)) {
        auto out = tryFilePathIcon(rawW, size);
        if (!out.empty()) return out;
    }

    // 2. Shell AppsFolder lookup by exact AUMID (handles Edge, Chrome, Firefox, Spotify UWP, PWAs, Store apps)
    if (!rawW.empty()) {
        auto out = tryAppsFolderIcon(rawW, size);
        if (!out.empty()) return out;

        std::wstring rawStem = stripExeSuffixW(rawW);
        if (rawStem != rawW) {
            out = tryAppsFolderIcon(rawStem, size);
            if (!out.empty()) return out;
        }
    }

    // 3. Running process lookup for candidate exe stems
    std::vector<std::wstring> candidates;
    auto pushCand = [&](const std::wstring& c) {
        std::wstring lc = toLowerWide(stripExeSuffixW(c));
        if (lc.empty()) return;
        for (const auto& e : candidates) {
            if (e == lc) return;
        }
        candidates.push_back(lc);
    };

    if (!rawW.empty()) {
        size_t bang = rawW.find(L'!');
        if (bang != std::wstring::npos && bang + 1 < rawW.size()) {
            pushCand(rawW.substr(bang + 1));
        }
        size_t slash = rawW.find_last_of(L"\\/");
        pushCand(slash != std::wstring::npos ? rawW.substr(slash + 1) : rawW);
    }
    if (!hintW.empty()) {
        pushCand(hintW);
    }

    std::wstring combinedLower = toLowerWide(rawW + L" " + hintW);
    if (combinedLower.find(L"edge") != std::wstring::npos) pushCand(L"msedge");
    if (combinedLower.find(L"chrome") != std::wstring::npos) pushCand(L"chrome");
    if (combinedLower.find(L"firefox") != std::wstring::npos) pushCand(L"firefox");
    if (combinedLower.find(L"spotify") != std::wstring::npos) pushCand(L"spotify");
    if (combinedLower.find(L"yandex") != std::wstring::npos) {
        pushCand(L"yandexmusic");
        pushCand(L"browser");
    }
    if (combinedLower.find(L"brave") != std::wstring::npos) pushCand(L"brave");
    if (combinedLower.find(L"opera") != std::wstring::npos) pushCand(L"opera");
    if (combinedLower.find(L"vivaldi") != std::wstring::npos) pushCand(L"vivaldi");
    if (combinedLower.find(L"vlc") != std::wstring::npos) pushCand(L"vlc");
    if (combinedLower.find(L"aimp") != std::wstring::npos) pushCand(L"aimp");
    if (combinedLower.find(L"foobar") != std::wstring::npos) pushCand(L"foobar2000");
    if (combinedLower.find(L"musicbee") != std::wstring::npos) pushCand(L"musicbee");
    if (combinedLower.find(L"telegram") != std::wstring::npos) pushCand(L"telegram");
    if (combinedLower.find(L"ayugram") != std::wstring::npos) pushCand(L"ayugram");

    for (const auto& stem : candidates) {
        std::wstring procExe = findRunningProcessExe(stem);
        if (!procExe.empty()) {
            auto out = tryFilePathIcon(procExe, size);
            if (!out.empty()) return out;
        }
    }

    // 4. Registry App Paths lookup
    for (const auto& stem : candidates) {
        std::wstring regExe = findAppPathInRegistry(stem);
        if (!regExe.empty()) {
            auto out = tryFilePathIcon(regExe, size);
            if (!out.empty()) return out;
        }
    }

    // 5. Fallback AppsFolder check with hint
    if (!hintW.empty() && hintW != rawW) {
        auto out = tryAppsFolderIcon(hintW, size);
        if (!out.empty()) return out;
    }

    return {};
}

std::string resolveAppDisplayName(const std::string& rawAppId) {
    if (rawAppId.empty()) return {};
    ScopedComInit com;
    std::wstring rawW = utf8ToWide(rawAppId);
    if (rawW.empty()) return {};

    IShellItem* item = nullptr;
    HRESULT hr = SHCreateItemInKnownFolder(FOLDERID_AppsFolder, 0, rawW.c_str(), IID_PPV_ARGS(&item));
    if (FAILED(hr) || !item) {
        std::wstring stem = stripExeSuffixW(rawW);
        if (stem != rawW) {
            hr = SHCreateItemInKnownFolder(FOLDERID_AppsFolder, 0, stem.c_str(), IID_PPV_ARGS(&item));
        }
    }
    if (SUCCEEDED(hr) && item) {
        PWSTR name = nullptr;
        if (SUCCEEDED(item->GetDisplayName(SIGDN_NORMALDISPLAY, &name)) && name) {
            std::string utf8 = wideToUtf8(name);
            CoTaskMemFree(name);
            item->Release();
            return utf8;
        }
        item->Release();
    }
    return {};
}

}
#else
#include <curl/curl.h>
#include <dbus/dbus.h>
#include <cstring>

static size_t writeCallback(char* data, size_t size, size_t nmemb, void* user) {
    auto* vec = static_cast<std::vector<uint8_t>*>(user);
    size_t total = size * nmemb;
    vec->insert(vec->end(), (uint8_t*)data, (uint8_t*)data + total);
    return total;
}

namespace ravex {

static std::string dbusStr(DBusMessageIter* iter) {
    if (!iter) return {};
    int type = dbus_message_iter_get_arg_type(iter);
    if (type != DBUS_TYPE_STRING && type != DBUS_TYPE_OBJECT_PATH) return {};
    const char* val = nullptr;
    dbus_message_iter_get_basic(iter, &val);
    return val ? std::string(val) : "";
}

static std::string getPlayerStatus(DBusConnection* conn, const char* player) {
    DBusMessage* msg = dbus_message_new_method_call(
        player, "/org/mpris/MediaPlayer2",
        "org.freedesktop.DBus.Properties", "Get");
    if (!msg) return "";

    const char* iface = "org.mpris.MediaPlayer2.Player";
    const char* prop = "PlaybackStatus";
    dbus_message_append_args(msg, DBUS_TYPE_STRING, &iface,
                             DBUS_TYPE_STRING, &prop,
                             DBUS_TYPE_INVALID);

    DBusError err;
    dbus_error_init(&err);
    DBusMessage* reply = dbus_connection_send_with_reply_and_block(conn, msg, 500, &err);
    dbus_message_unref(msg);

    if (!reply) {
        dbus_error_free(&err);
        return "";
    }

    std::string result;
    DBusMessageIter iter, sub;
    dbus_message_iter_init(reply, &iter);
    if (dbus_message_iter_get_arg_type(&iter) == DBUS_TYPE_VARIANT) {
        dbus_message_iter_recurse(&iter, &sub);
        result = dbusStr(&sub);
    }
    dbus_message_unref(reply);
    return result;
}

static std::string getMetadataStr(DBusConnection* conn, const char* player, const char* key) {
    DBusMessage* msg = dbus_message_new_method_call(
        player, "/org/mpris/MediaPlayer2",
        "org.freedesktop.DBus.Properties", "Get");
    if (!msg) return "";

    const char* iface = "org.mpris.MediaPlayer2.Player";
    const char* prop = "Metadata";
    dbus_message_append_args(msg, DBUS_TYPE_STRING, &iface,
                             DBUS_TYPE_STRING, &prop,
                             DBUS_TYPE_INVALID);

    DBusError err;
    dbus_error_init(&err);
    DBusMessage* reply = dbus_connection_send_with_reply_and_block(conn, msg, 500, &err);
    dbus_message_unref(msg);

    if (!reply) {
        dbus_error_free(&err);
        return {};
    }

    std::string result;
    DBusMessageIter iter, sub, dict, entry, variant, val;
    dbus_message_iter_init(reply, &iter);
    if (dbus_message_iter_get_arg_type(&iter) != DBUS_TYPE_VARIANT) {
        dbus_message_unref(reply);
        return {};
    }
    dbus_message_iter_recurse(&iter, &sub);
    if (dbus_message_iter_get_arg_type(&sub) != DBUS_TYPE_ARRAY) {
        dbus_message_unref(reply);
        return {};
    }
    dbus_message_iter_recurse(&sub, &dict);
    while (dbus_message_iter_get_arg_type(&dict) == DBUS_TYPE_DICT_ENTRY) {
        dbus_message_iter_recurse(&dict, &entry);
        std::string entryKey = dbusStr(&entry);
        dbus_message_iter_next(&entry);

        if (dbus_message_iter_get_arg_type(&entry) == DBUS_TYPE_VARIANT) {
            dbus_message_iter_recurse(&entry, &variant);

            if (entryKey == key) {
                if (dbus_message_iter_get_arg_type(&variant) == DBUS_TYPE_STRING) {
                    result = dbusStr(&variant);
                } else if (dbus_message_iter_get_arg_type(&variant) == DBUS_TYPE_ARRAY) {
                    dbus_message_iter_recurse(&variant, &val);
                    if (dbus_message_iter_get_arg_type(&val) == DBUS_TYPE_STRING) {
                        result = dbusStr(&val);
                    }
                }
                dbus_message_unref(reply);
                return result;
            }
        }
        dbus_message_iter_next(&dict);
    }

    dbus_message_unref(reply);
    return result;
}

MediaInfo queryNowPlaying() {
    MediaInfo info{};
    info.valid = false;

    DBusError err;
    dbus_error_init(&err);
    DBusConnection* conn = dbus_bus_get(DBUS_BUS_SESSION, &err);
    if (!conn) {
        dbus_error_free(&err);
        return info;
    }

    DBusMessage* msg = dbus_message_new_method_call(
        "org.freedesktop.DBus", "/",
        "org.freedesktop.DBus", "ListNames");
    if (!msg) {
        dbus_connection_unref(conn);
        return info;
    }

    DBusMessage* reply = dbus_connection_send_with_reply_and_block(conn, msg, 1000, &err);
    dbus_message_unref(msg);
    if (!reply) {
        dbus_error_free(&err);
        dbus_connection_unref(conn);
        return info;
    }

    std::vector<std::string> players;
    DBusMessageIter iter, sub;
    dbus_message_iter_init(reply, &iter);
    if (dbus_message_iter_get_arg_type(&iter) == DBUS_TYPE_ARRAY) {
        dbus_message_iter_recurse(&iter, &sub);
        while (dbus_message_iter_get_arg_type(&sub) == DBUS_TYPE_STRING) {
            std::string name = dbusStr(&sub);
            if (name.find("org.mpris.MediaPlayer2.") == 0) {
                players.push_back(name);
            }
            dbus_message_iter_next(&sub);
        }
    }
    dbus_message_unref(reply);

    static const std::vector<std::string> blocked = {
        "tdesktop", "discord", "slack", "teams", "signal",
        "whatsapp", "zoom", "skype", "pidgin", "hexchat"
    };
    static const std::vector<std::string> priority = {
        "spotify", "spotifyd", "vlc", "mpv", "strawberry", "audacious",
        "rhythmbox", "clementine", "amarok", "deadbeef", "pragha",
        "firefox", "chromium", "chrome", "opera", "brave", "webkit",
    };

    int fallbackIdx = -1;
    int selectedIdx = -1;

    for (int i = 0; i < (int)players.size(); i++) {
        const auto& player = players[i];
        std::string status = getPlayerStatus(conn, player.c_str());
        if (status.empty() || status == "Stopped") continue;

        std::string playerName = player.substr(strlen("org.mpris.MediaPlayer2."));

        int blockedFlag = 0;
        for (const auto& b : blocked) {
            if (playerName.find(b) != std::string::npos) {
                blockedFlag = 1;
                break;
            }
        }
        if (blockedFlag) continue;

        int isPriority = 0;
        for (const auto& p : priority) {
            if (playerName.find(p) != std::string::npos) {
                isPriority = 1;
                break;
            }
        }
        if (isPriority) {
            selectedIdx = i;
            break;
        }

        if (fallbackIdx < 0) {
            fallbackIdx = i;
        }
    }

    int useIdx = selectedIdx >= 0 ? selectedIdx : fallbackIdx;
    if (useIdx >= 0) {
        const auto& player = players[useIdx];
        std::string status = getPlayerStatus(conn, player.c_str());
        info.title = getMetadataStr(conn, player.c_str(), "xesam:title");
        info.artist = getMetadataStr(conn, player.c_str(), "xesam:artist");
        info.album = getMetadataStr(conn, player.c_str(), "xesam:album");
        info.artUrl = getMetadataStr(conn, player.c_str(), "mpris:artUrl");
        info.status = status;
        info.valid = true;
    }

    dbus_connection_unref(conn);
    dbus_error_free(&err);
    return info;
}

std::vector<uint8_t> downloadArt(const std::string& url) {
    if (url.empty()) return {};
    std::vector<uint8_t> result;
    CURL* curl = curl_easy_init();
    if (!curl) return {};
    curl_easy_setopt(curl, CURLOPT_URL, url.c_str());
    curl_easy_setopt(curl, CURLOPT_WRITEFUNCTION, writeCallback);
    curl_easy_setopt(curl, CURLOPT_WRITEDATA, &result);
    curl_easy_setopt(curl, CURLOPT_TIMEOUT, 5L);
    curl_easy_setopt(curl, CURLOPT_FOLLOWLOCATION, 1L);
    curl_easy_setopt(curl, CURLOPT_USERAGENT, "RaveX/1.0");
    curl_easy_perform(curl);
    curl_easy_cleanup(curl);
    return result;
}

std::vector<uint8_t> extractAppIconRgba(const std::string&, const std::string&, int) {
    return {};
}

std::string resolveAppDisplayName(const std::string&) {
    return {};
}

}
#endif
