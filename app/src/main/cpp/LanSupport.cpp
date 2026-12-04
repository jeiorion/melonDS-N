#include "LanSupport.h"

#include <atomic>
#include <cstdio>
#include <cstring>
#include <deque>
#include <future>
#include <memory>
#include <mutex>

#include "net/MPInterface.h"
#include "net/LAN.h"
#include "MelonLog.h"

using namespace melonDS;

namespace LanSupport
{
    // Same default as the desktop frontend (MP.RecvTimeout)
    static const int kRecvTimeoutMs = 25;
    static const char* TAG = "LanSupport";

    // Lock order: commandMutex may be held while waking the emulator thread (which takes the emulator thread mutex).
    // The emulator thread must therefore never take commandMutex while holding its own mutex: needsTicking() is
    // lock-free for that reason
    static std::mutex commandMutex;
    static std::deque<std::function<void()>> pendingCommands;
    static std::atomic_int pendingCommandCount = 0;
    static bool emulatorThreadRunning = false;
    static std::function<void()> wakeEmulatorThread;

    // Only accessed from the emulator thread
    static bool wifiPoweredOn = false;
    static int wifiInstance = 0;

    // melonDS' LAN protocol only announces that a player is ready to receive MP frames (Cmd_PlayerConnect) when its
    // emulated wifi is turned on, and does not tell players who join later. If our wifi is already on when someone
    // joins, they would never consider us connected. To fix that, the announcement is repeated a few times (to also
    // reach clients whose direct connections are still being established) whenever the set of players changes
    static const int kReannounceIntervalTicks = 60;
    static const int kReannounceCount = 3;
    static int lastConnectedPlayersMask = 0;
    static int reannouncesLeft = 0;
    static int ticksUntilReannounce = 0;

    static std::atomic_bool sessionActive = false;
    static std::atomic_bool sessionIsHost = false;

    static LAN* currentLan()
    {
        if (MPInterface::GetType() != MPInterface_LAN)
            return nullptr;

        return static_cast<LAN*>(&MPInterface::Get());
    }

    static void ensureLanInterface(int recvTimeoutMs, int staleThresholdMs)
    {
        if (MPInterface::GetType() != MPInterface_LAN)
        {
            MPInterface::Set(MPInterface_LAN);
            MPInterface::Get().SetRecvTimeout(kRecvTimeoutMs);
        }

        currentLan()->SetTimings(recvTimeoutMs, staleThresholdMs);
    }

    static void resetInterface()
    {
        if (MPInterface::GetType() != MPInterface_Dummy)
            MPInterface::Set(MPInterface_Dummy);

        sessionActive = false;
        sessionIsHost = false;
    }

    static void doEndSession()
    {
        if (LAN* lan = currentLan())
        {
            // Tell the other players that this DS is no longer receiving MP frames before leaving
            if (wifiPoweredOn && sessionActive)
                lan->End(wifiInstance);

            lan->EndSession();
        }

        resetInterface();
    }

    // Executes the given function on the emulator thread and waits for its result. If the emulator thread is not
    // running, the function is executed immediately on the calling thread, since nothing else can be using LAN
    template<typename T>
    static T runOnEmulatorThread(std::function<T()> function)
    {
        auto task = std::make_shared<std::packaged_task<T()>>(std::move(function));
        std::future<T> result = task->get_future();

        bool executeNow;
        {
            std::lock_guard<std::mutex> lock(commandMutex);
            executeNow = !emulatorThreadRunning;
            if (!executeNow)
            {
                pendingCommands.emplace_back([task]() { (*task)(); });
                pendingCommandCount++;
                // Woken up while holding commandMutex, so that the emulator thread cannot finish (and its mutex be
                // destroyed) in the meantime: it takes commandMutex in onEmulatorThreadStopped() before exiting
                if (wakeEmulatorThread)
                    wakeEmulatorThread();
            }
        }

        if (executeNow)
            (*task)();

        return result.get();
    }

    static void runPendingCommands()
    {
        for (;;)
        {
            std::function<void()> command;
            {
                std::lock_guard<std::mutex> lock(commandMutex);
                if (pendingCommands.empty())
                    return;

                command = std::move(pendingCommands.front());
                pendingCommands.pop_front();
                pendingCommandCount--;
            }
            command();
        }
    }

    void onEmulatorThreadStarted()
    {
        std::lock_guard<std::mutex> lock(commandMutex);
        emulatorThreadRunning = true;
    }

    void onEmulatorThreadStopped()
    {
        {
            std::lock_guard<std::mutex> lock(commandMutex);
            emulatorThreadRunning = false;
        }

        // Make sure nobody is left waiting for a command, then close the session since the emulated DS is gone
        runPendingCommands();
        doEndSession();
        wifiPoweredOn = false;
    }

    static void reannounceIfPlayersChanged()
    {
        LAN* lan = currentLan();
        if (!lan || !sessionActive)
        {
            lastConnectedPlayersMask = 0;
            reannouncesLeft = 0;
            return;
        }

        static int ticksUntilPlayerCheck = 0;
        if (--ticksUntilPlayerCheck <= 0)
        {
            ticksUntilPlayerCheck = 15;

            int mask = 0;
            for (const LAN::Player& player : lan->GetPlayerList())
            {
                if (player.Status == LAN::Player_Host || player.Status == LAN::Player_Client)
                    mask |= 1 << player.ID;
            }

            if (mask != lastConnectedPlayersMask)
            {
                lastConnectedPlayersMask = mask;
                reannouncesLeft = kReannounceCount;
                ticksUntilReannounce = kReannounceIntervalTicks;
            }
        }

        if (reannouncesLeft > 0 && --ticksUntilReannounce <= 0)
        {
            reannouncesLeft--;
            ticksUntilReannounce = kReannounceIntervalTicks;
            if (wifiPoweredOn)
                lan->Begin(wifiInstance);
        }
    }

    void tick()
    {
        runPendingCommands();
        MPInterface::Get().Process();
        reannounceIfPlayersChanged();
    }

    bool needsTicking()
    {
        return sessionActive || pendingCommandCount > 0;
    }

    void onWifiPowerChanged(bool poweredOn, int instance)
    {
        wifiPoweredOn = poweredOn;
        wifiInstance = instance;
    }

    void setWakeEmulatorThreadCallback(std::function<void()> callback)
    {
        wakeEmulatorThread = std::move(callback);
    }

    bool startHost(const std::string& playerName, int numPlayers, int recvTimeoutMs, int staleThresholdMs)
    {
        return runOnEmulatorThread<bool>([playerName, numPlayers, recvTimeoutMs, staleThresholdMs]() {
            doEndSession();
            ensureLanInterface(recvTimeoutMs, staleThresholdMs);

            bool success = currentLan()->StartHost(playerName.c_str(), numPlayers);
            if (success)
            {
                sessionActive = true;
                sessionIsHost = true;
                if (wifiPoweredOn)
                    currentLan()->Begin(wifiInstance);
                LOG_INFO(TAG, "Started LAN host for %d players", numPlayers);
            }
            else
            {
                LOG_WARN(TAG, "Failed to start LAN host");
                resetInterface();
            }
            return success;
        });
    }

    bool startClient(const std::string& playerName, const std::string& hostAddress, int recvTimeoutMs, int staleThresholdMs)
    {
        return runOnEmulatorThread<bool>([playerName, hostAddress, recvTimeoutMs, staleThresholdMs]() {
            doEndSession();
            ensureLanInterface(recvTimeoutMs, staleThresholdMs);

            // Blocks for up to 5 seconds while connecting
            bool success = currentLan()->StartClient(playerName.c_str(), hostAddress.c_str());
            if (success)
            {
                sessionActive = true;
                sessionIsHost = false;
                if (wifiPoweredOn)
                    currentLan()->Begin(wifiInstance);
                LOG_INFO(TAG, "Connected to LAN host %s", hostAddress.c_str());
            }
            else
            {
                LOG_WARN(TAG, "Failed to connect to LAN host %s", hostAddress.c_str());
                resetInterface();
            }
            return success;
        });
    }

    void setTimings(int recvTimeoutMs, int staleThresholdMs)
    {
        runOnEmulatorThread<bool>([recvTimeoutMs, staleThresholdMs]() {
            if (LAN* lan = currentLan())
                lan->SetTimings(recvTimeoutMs, staleThresholdMs);
            return true;
        });
    }

    void endSession()
    {
        runOnEmulatorThread<bool>([]() {
            doEndSession();
            return true;
        });
    }

    std::vector<PlayerInfo> getPlayers()
    {
        return runOnEmulatorThread<std::vector<PlayerInfo>>([]() {
            std::vector<PlayerInfo> players;
            LAN* lan = currentLan();
            if (!lan)
                return players;

            for (const LAN::Player& player : lan->GetPlayerList())
            {
                // Addresses are stored in network byte order
                u32 ip = player.Address;
                char address[16];
                snprintf(address, sizeof(address), "%u.%u.%u.%u", ip & 0xFF, (ip >> 8) & 0xFF, (ip >> 16) & 0xFF, ip >> 24);

                players.push_back(PlayerInfo {
                    .id = player.ID,
                    .name = std::string(player.Name, strnlen(player.Name, sizeof(player.Name))),
                    .status = (int) player.Status,
                    .ping = (int) player.Ping,
                    .address = address,
                    .isLocalPlayer = player.IsLocalPlayer,
                });
            }
            return players;
        });
    }

    int getMaxPlayers()
    {
        return runOnEmulatorThread<int>([]() {
            LAN* lan = currentLan();
            return lan ? lan->GetMaxPlayers() : 0;
        });
    }

    bool isSessionActive()
    {
        return sessionActive;
    }

    bool isHost()
    {
        return sessionIsHost;
    }
}
