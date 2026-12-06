#pragma once
#include <string>
#include <vector>
#include <cstdint>

namespace ravex {

struct MediaInfo {
    std::string title;
    std::string artist;
    std::string album;
    std::string artUrl;
    std::string status;
    std::string appName;
    std::string appId;
    bool valid;
};

MediaInfo queryNowPlaying();
std::vector<uint8_t> downloadArt(const std::string& url);
std::vector<uint8_t> extractAppIconRgba(const std::string& rawAppId, const std::string& appHint, int size);
std::string resolveAppDisplayName(const std::string& rawAppId);

}
