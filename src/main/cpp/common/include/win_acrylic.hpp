#pragma once

#ifdef _WIN32
#include <windows.h>
#include <dwmapi.h>
#include <cstdint>
#include <cstring>
#include <cmath>
#include <string>
#include <algorithm>

#pragma comment(lib, "dwmapi.lib")

namespace ravex::win_acrylic {

struct ACCENT_POLICY {
    int AccentState;
    int AccentFlags;
    DWORD GradientColor;
    int AnimationId;
};

struct WINDOWCOMPOSITIONATTRIBDATA {
    int Attrib;
    PVOID pvData;
    SIZE_T cbData;
};

using SetWindowCompositionAttributeFn = BOOL(WINAPI*)(HWND, WINDOWCOMPOSITIONATTRIBDATA*);

// Applies Windows 10/11 Acrylic Blur Behind to a native Win32 window.
// Pixels painted with alpha=0 in the client area reveal the frosted acrylic backdrop.
inline bool apply(HWND hwnd, uint8_t opacity, COLORREF tintRgb) {
    if (!hwnd) return false;

    MARGINS margins = {-1, -1, -1, -1};
    DwmExtendFrameIntoClientArea(hwnd, &margins);

    HMODULE user32 = GetModuleHandleW(L"user32.dll");
    if (!user32) return false;
    auto fn = reinterpret_cast<SetWindowCompositionAttributeFn>(
        GetProcAddress(user32, "SetWindowCompositionAttribute"));
    if (!fn) return false;

    ACCENT_POLICY policy{};
    policy.AccentState = 4; // ACCENT_ENABLE_ACRYLICBLURBEHIND
    policy.AccentFlags = 0; // Matches AcrylicBlur.java on Windows 10/11
    // GradientColor is AABBGGRR; COLORREF is 0x00BBGGRR
    policy.GradientColor = (static_cast<DWORD>(opacity) << 24) | (static_cast<DWORD>(tintRgb) & 0x00FFFFFFu);
    policy.AnimationId = 0;

    WINDOWCOMPOSITIONATTRIBDATA data{};
    data.Attrib = 19; // WCA_ACCENT_POLICY
    data.pvData = &policy;
    data.cbData = sizeof(policy);

    BOOL ok = fn(hwnd, &data);
    SetWindowPos(hwnd, nullptr, 0, 0, 0, 0,
        SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOACTIVATE | SWP_FRAMECHANGED);
    return ok != FALSE;
}

// 32-bit top-down premultiplied ARGB DIB surface for painting crisp UI over DWM Acrylic.
struct Surface {
    HDC dc = nullptr;
    HBITMAP bmp = nullptr;
    HGDIOBJ oldBmp = nullptr;
    uint32_t* pixels = nullptr;
    int w = 0;
    int h = 0;

    Surface(HDC refDc, int width, int height) : w(width), h(height) {
        if (w <= 0 || h <= 0) return;
        dc = CreateCompatibleDC(refDc);
        BITMAPINFO bmi{};
        bmi.bmiHeader.biSize = sizeof(BITMAPINFOHEADER);
        bmi.bmiHeader.biWidth = w;
        bmi.bmiHeader.biHeight = -h; // top-down
        bmi.bmiHeader.biPlanes = 1;
        bmi.bmiHeader.biBitCount = 32;
        bmi.bmiHeader.biCompression = BI_RGB;
        void* bits = nullptr;
        bmp = CreateDIBSection(refDc, &bmi, DIB_RGB_COLORS, &bits, nullptr, 0);
        if (bmp && bits) {
            oldBmp = SelectObject(dc, bmp);
            pixels = static_cast<uint32_t*>(bits);
            std::memset(pixels, 0, static_cast<size_t>(w) * static_cast<size_t>(h) * 4);
        }
    }

    ~Surface() {
        if (dc && oldBmp) SelectObject(dc, oldBmp);
        if (bmp) DeleteObject(bmp);
        if (dc) DeleteDC(dc);
    }

    Surface(const Surface&) = delete;
    Surface& operator=(const Surface&) = delete;

    bool valid() const { return dc != nullptr && pixels != nullptr; }

    static inline uint32_t blend_over(uint32_t dst, uint8_t sr, uint8_t sg, uint8_t sb, uint8_t sa) {
        if (sa == 0) return dst;
        if (sa == 255) {
            return (0xFFu << 24) | (static_cast<uint32_t>(sr) << 16) | (static_cast<uint32_t>(sg) << 8) | sb;
        }
        uint32_t da = (dst >> 24) & 0xFFu;
        uint32_t dr = (dst >> 16) & 0xFFu;
        uint32_t dg = (dst >> 8)  & 0xFFu;
        uint32_t db =  dst        & 0xFFu;

        uint32_t inv = 255u - sa;
        uint32_t outA = sa + (da * inv + 127u) / 255u;
        uint32_t outR = (static_cast<uint32_t>(sr) * sa + dr * inv + 127u) / 255u;
        uint32_t outG = (static_cast<uint32_t>(sg) * sa + dg * inv + 127u) / 255u;
        uint32_t outB = (static_cast<uint32_t>(sb) * sa + db * inv + 127u) / 255u;
        if (outA > 255u) outA = 255u;
        if (outR > 255u) outR = 255u;
        if (outG > 255u) outG = 255u;
        if (outB > 255u) outB = 255u;
        return (outA << 24) | (outR << 16) | (outG << 8) | outB;
    }

    void blend_rect(int x, int y, int rw, int rh, COLORREF rgb, uint8_t alpha) {
        if (!valid() || alpha == 0) return;
        int x0 = (std::max)(0, x);
        int y0 = (std::max)(0, y);
        int x1 = (std::min)(w, x + rw);
        int y1 = (std::min)(h, y + rh);
        uint8_t r = GetRValue(rgb);
        uint8_t g = GetGValue(rgb);
        uint8_t b = GetBValue(rgb);
        for (int py = y0; py < y1; py++) {
            uint32_t* row = pixels + static_cast<size_t>(py) * w;
            for (int px = x0; px < x1; px++) {
                row[px] = blend_over(row[px], r, g, b, alpha);
            }
        }
    }

    void draw_border(int x, int y, int rw, int rh, COLORREF rgb, uint8_t alpha) {
        if (rw <= 0 || rh <= 0) return;
        blend_rect(x, y, rw, 1, rgb, alpha);
        blend_rect(x, y + rh - 1, rw, 1, rgb, alpha);
        if (rh > 2) {
            blend_rect(x, y + 1, 1, rh - 2, rgb, alpha);
            blend_rect(x + rw - 1, y + 1, 1, rh - 2, rgb, alpha);
        }
    }

    // Marks a GDI-painted rectangle opaque (alpha = 0xFF).
    void mark_opaque_rect(int x, int y, int rw, int rh) {
        if (!valid()) return;
        int x0 = (std::max)(0, x);
        int y0 = (std::max)(0, y);
        int x1 = (std::min)(w, x + rw);
        int y1 = (std::min)(h, y + rh);
        for (int py = y0; py < y1; py++) {
            uint32_t* row = pixels + static_cast<size_t>(py) * w;
            for (int px = x0; px < x1; px++) {
                row[px] |= 0xFF000000u;
            }
        }
    }

    // Marks pixels inside a rounded rectangle opaque while preserving transparent outside corners.
    void mark_opaque_round_rect(int x, int y, int rw, int rh, int radius) {
        if (!valid()) return;
        int x0 = (std::max)(0, x);
        int y0 = (std::max)(0, y);
        int x1 = (std::min)(w, x + rw);
        int y1 = (std::min)(h, y + rh);
        float r = static_cast<float>(radius);
        float r2 = r * r;
        for (int py = y0; py < y1; py++) {
            uint32_t* row = pixels + static_cast<size_t>(py) * w;
            float ly = (py - y) + 0.5f;
            float cy = (ly < r) ? r : (ly > rh - r ? rh - r : ly);
            float dy = ly - cy;
            float dy2 = dy * dy;
            for (int px = x0; px < x1; px++) {
                float lx = (px - x) + 0.5f;
                float cx = (lx < r) ? r : (lx > rw - r ? rw - r : lx);
                float dx = lx - cx;
                if (dx * dx + dy2 <= r2 + 0.5f) {
                    row[px] |= 0xFF000000u;
                }
            }
        }
    }

    // Draws a smooth antialiased SDF rounded rectangle with vertical gradient fill,
    // crisp 1px border, and subtle top inner specular highlight directly on the 32bpp surface.
    void draw_aa_round_key(int x, int y, int rw, int rh, float radius,
                           COLORREF topFill, COLORREF botFill, COLORREF borderCol,
                           uint8_t fillAlpha = 242, uint8_t borderAlpha = 210) {
        if (!valid() || rw <= 2 || rh <= 2) return;
        int x0 = (std::max)(0, x - 1);
        int y0 = (std::max)(0, y - 1);
        int x1 = (std::min)(w, x + rw + 1);
        int y1 = (std::min)(h, y + rh + 1);

        float hw = rw * 0.5f;
        float hh = rh * 0.5f;
        float r = (std::min)(radius, (std::min)(hw, hh));
        float cx = x + hw;
        float cy = y + hh;

        float tr = GetRValue(topFill), tg = GetGValue(topFill), tb = GetBValue(topFill);
        float br = GetRValue(botFill), bg = GetGValue(botFill), bb = GetBValue(botFill);
        uint8_t or_ = GetRValue(borderCol), og_ = GetGValue(borderCol), ob_ = GetBValue(borderCol);

        for (int py = y0; py < y1; py++) {
            uint32_t* row = pixels + static_cast<size_t>(py) * w;
            float fy = py + 0.5f;
            float tGrad = (std::max)(0.0f, (std::min)(1.0f, (fy - y) / static_cast<float>(rh)));
            uint8_t fr = static_cast<uint8_t>(tr + (br - tr) * tGrad);
            uint8_t fg = static_cast<uint8_t>(tg + (bg - tg) * tGrad);
            uint8_t fb = static_cast<uint8_t>(tb + (bb - tb) * tGrad);

            float qy = std::fabs(fy - cy) - (hh - r);
            float oy = (std::max)(qy, 0.0f);
            float oy2 = oy * oy;

            for (int px = x0; px < x1; px++) {
                float fx = px + 0.5f;
                float qx = std::fabs(fx - cx) - (hw - r);
                float ox = (std::max)(qx, 0.0f);
                float dist = std::sqrt(ox * ox + oy2) + (std::min)((std::max)(qx, qy), 0.0f) - r;

                // Outer AA coverage (dist <= 0 is inside)
                float outerCov = (std::max)(0.0f, (std::min)(1.0f, 0.5f - dist));
                if (outerCov <= 0.0f) continue;

                // Inner fill coverage (1px inset for crisp 1px border)
                float innerCov = (std::max)(0.0f, (std::min)(1.0f, -0.5f - dist));
                float borderCov = outerCov - innerCov;

                if (innerCov > 0.0f) {
                    uint8_t a = static_cast<uint8_t>(innerCov * fillAlpha + 0.5f);
                    row[px] = blend_over(row[px], fr, fg, fb, a);
                    // Subtle 1px top inner highlight just inside top edge
                    if (fy - y >= 1.0f && fy - y < 2.1f && innerCov > 0.5f) {
                        row[px] = blend_over(row[px], 255, 255, 255, 48);
                    }
                }
                if (borderCov > 0.0f) {
                    uint8_t ba = static_cast<uint8_t>(borderCov * borderAlpha + 0.5f);
                    row[px] = blend_over(row[px], or_, og_, ob_, ba);
                }
            }
        }
    }

    // Renders antialiased text onto the 32bpp surface without corrupting DWM alpha.
    void draw_text(int x, int y, int rw, int rh, const std::wstring& text, COLORREF color, HFONT font, UINT align) {
        if (!valid() || text.empty() || rw <= 0 || rh <= 0) return;

        HDC sdc = CreateCompatibleDC(dc);
        BITMAPINFO bmi{};
        bmi.bmiHeader.biSize = sizeof(BITMAPINFOHEADER);
        bmi.bmiHeader.biWidth = rw;
        bmi.bmiHeader.biHeight = -rh;
        bmi.bmiHeader.biPlanes = 1;
        bmi.bmiHeader.biBitCount = 32;
        bmi.bmiHeader.biCompression = BI_RGB;
        void* sbits = nullptr;
        HBITMAP sbmp = CreateDIBSection(dc, &bmi, DIB_RGB_COLORS, &sbits, nullptr, 0);
        if (!sbmp || !sbits) {
            if (sbmp) DeleteObject(sbmp);
            DeleteDC(sdc);
            return;
        }
        HGDIOBJ oldBmpScratch = SelectObject(sdc, sbmp);
        std::memset(sbits, 0, static_cast<size_t>(rw) * static_cast<size_t>(rh) * 4);

        // Use grayscale antialiased quality so RGB luminance directly gives clean alpha coverage
        HFONT aaFont = nullptr;
        LOGFONTW lf{};
        if (font && GetObjectW(font, sizeof(lf), &lf) > 0) {
            lf.lfQuality = ANTIALIASED_QUALITY;
            aaFont = CreateFontIndirectW(&lf);
        }
        HFONT oldFont = (HFONT)SelectObject(sdc, aaFont ? aaFont : font);
        SetTextColor(sdc, RGB(255, 255, 255));
        SetBkMode(sdc, TRANSPARENT);
        RECT rc = {0, 0, rw, rh};
        DrawTextW(sdc, text.c_str(), static_cast<int>(text.size()), &rc,
            align | DT_SINGLELINE | DT_VCENTER | DT_NOPREFIX);
        GdiFlush();

        uint8_t tr = GetRValue(color);
        uint8_t tg = GetGValue(color);
        uint8_t tb = GetBValue(color);
        const uint32_t* src = static_cast<const uint32_t*>(sbits);

        for (int sy = 0; sy < rh; sy++) {
            int dy = y + sy;
            if (dy < 0 || dy >= h) continue;
            uint32_t* dstRow = pixels + static_cast<size_t>(dy) * w;
            const uint32_t* srcRow = src + static_cast<size_t>(sy) * rw;
            for (int sx = 0; sx < rw; sx++) {
                int dx = x + sx;
                if (dx < 0 || dx >= w) continue;
                uint32_t sp = srcRow[sx];
                uint8_t cov = static_cast<uint8_t>((sp >> 8) & 0xFFu); // green channel of white-on-black text
                if (cov == 0) continue;
                dstRow[dx] = blend_over(dstRow[dx], tr, tg, tb, cov);
            }
        }

        SelectObject(sdc, oldFont);
        if (aaFont) DeleteObject(aaFont);
        SelectObject(sdc, oldBmpScratch);
        DeleteObject(sbmp);
        DeleteDC(sdc);
    }

    void blit_to(HDC target) const {
        if (!valid() || !target) return;
        BitBlt(target, 0, 0, w, h, dc, 0, 0, SRCCOPY);
    }
};

} // namespace ravex::win_acrylic
#endif
