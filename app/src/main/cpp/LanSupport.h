#ifndef LANSUPPORT_H
#define LANSUPPORT_H

#include <functional>
#include <string>
#include <vector>

// LAN multiplayer support for the Android frontend.
//
// melonDS' LAN implementation (net/LAN.cpp) is not thread-safe with respect to the emulator: the emulated DS
// sends/receives packets through MPInterface from the emulator thread, while session management (host, join, leave)
// would come from the UI. To avoid races, every LAN operation is queued and executed on the emulator thread, either
// between frames or while the emulator is paused (the paused emulator thread keeps ticking LAN while a session is
// active so that other players can still connect and the session stays alive).
namespace LanSupport
{
    struct PlayerInfo
    {
        int id;
        std::string name;
        int status;
        int ping;
        std::string address;
        bool isLocalPlayer;
    };

    // Called by the emulator thread
    void onEmulatorThreadStarted();
    void onEmulatorThreadStopped();
    // Runs pending commands and processes LAN traffic. Must only be called from the emulator thread
    void tick();
    // Whether the paused emulator thread should keep ticking (session active or commands pending)
    bool needsTicking();
    // Called (from the emulator thread) when the emulated DS turns its wifi hardware on or off. If a session is
    // started while wifi is already on, the "ready to receive MP frames" signal (MPInterface::Begin) must be sent then,
    // otherwise the other players never consider this player connected and the game cannot connect to them
    void onWifiPowerChanged(bool poweredOn, int instance);
    // Callback used to wake up the paused emulator thread when a command is submitted
    void setWakeEmulatorThreadCallback(std::function<void()> callback);

    // Can be called from any thread. These block until the emulator thread executes them
    // recvTimeoutMs/staleThresholdMs: network timing tolerances, see LAN::SetTimings()
    bool startHost(const std::string& playerName, int numPlayers, int recvTimeoutMs, int staleThresholdMs);
    bool startClient(const std::string& playerName, const std::string& hostAddress, int recvTimeoutMs, int staleThresholdMs);
    // Changes the timing tolerances of the current session (and of the next ones)
    void setTimings(int recvTimeoutMs, int staleThresholdMs);
    void endSession();
    std::vector<PlayerInfo> getPlayers();
    int getMaxPlayers();

    // Lock-free, can be called from any thread
    bool isSessionActive();
    bool isHost();
}

#endif //LANSUPPORT_H
