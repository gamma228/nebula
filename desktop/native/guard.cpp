// WFP objects are owned by the UI process, never by the disposable VPN core.
// This DLL never changes a Windows Firewall profile or creates persistent rules.
#define WIN32_LEAN_AND_MEAN
#define _WIN32_WINNT 0x0A00
#include <winsock2.h>
#include <ws2tcpip.h>
#include <windows.h>
#include <initguid.h>
#include <fwpmu.h>
#include <iphlpapi.h>
#include <objbase.h>
#include <new>

namespace {
struct Guard {
    HANDLE engine{};
    GUID layer{};
    UINT64 permits[9]{}; // server on three layers, TUN on six
    unsigned count{};
};
struct Plane {
    const GUID* key;
    bool ipv6;
    enum Kind { App, Transport, Packet } kind;
};
const Plane planes[] = {
    { &FWPM_LAYER_ALE_AUTH_CONNECT_V4, false, Plane::App },
    { &FWPM_LAYER_ALE_AUTH_CONNECT_V6, true, Plane::App },
    { &FWPM_LAYER_OUTBOUND_TRANSPORT_V4, false, Plane::Transport },
    { &FWPM_LAYER_OUTBOUND_TRANSPORT_V6, true, Plane::Transport },
    { &FWPM_LAYER_OUTBOUND_IPPACKET_V4, false, Plane::Packet },
    { &FWPM_LAYER_OUTBOUND_IPPACKET_V6, true, Plane::Packet }
};

DWORD add(Guard& g, const Plane& plane, FWPM_FILTER_CONDITION0* conditions,
          UINT32 count, UINT64* id = nullptr) {
    FWPM_FILTER0 filter{};
    filter.displayData.name = const_cast<PWSTR>(L"Nebula VPN Kill Switch");
    filter.layerKey = *plane.key;
    filter.subLayerKey = g.layer;
    filter.action.type = count ? FWP_ACTION_PERMIT : FWP_ACTION_BLOCK;
    // Soft permits leave other firewall providers' restrictions intact.
    filter.weight.type = FWP_UINT8;
    filter.weight.uint8 = count ? 12 : 1;
    filter.numFilterConditions = count;
    filter.filterCondition = conditions;
    return FwpmFilterAdd0(g.engine, &filter, nullptr, id);
}

DWORD install(Guard& g) {
    FWPM_SUBLAYER0 sub{};
    sub.subLayerKey = g.layer;
    sub.displayData.name = const_cast<PWSTR>(L"Nebula VPN");
    sub.weight = 0xfffe;
    DWORD status = FwpmSubLayerAdd0(g.engine, &sub, nullptr);
    if (status) return status;
    FWPM_FILTER_CONDITION0 local{};
    local.fieldKey = FWPM_CONDITION_FLAGS;
    local.matchType = FWP_MATCH_FLAGS_ALL_SET;
    local.conditionValue.type = FWP_UINT32;
    local.conditionValue.uint32 = FWP_CONDITION_FLAG_IS_LOOPBACK;
    for (const auto& plane : planes) {
        if ((status = add(g, plane, &local, 1))) return status;
        if ((status = add(g, plane, nullptr, 0))) return status;
    }
    return ERROR_SUCCESS;
}

// Install a replacement set atomically. During restart a null endpoint seals
// the old interface and server before any new process receives its config.
DWORD replace(Guard& g, FWP_BYTE_BLOB* app, const BYTE* address, int size, UINT16 port, UINT64 luid) {
    UINT64 pending[9]{};
    unsigned n = 0;
    DWORD status = FwpmTransactionBegin0(g.engine, 0);
    if (status) return status;
    for (unsigned i = 0; i < g.count && !status; ++i)
        status = FwpmFilterDeleteById0(g.engine, g.permits[i]);
    for (const auto& plane : planes) {
        if (status) break;
        if (luid) {
            FWPM_FILTER_CONDITION0 nic{};
            nic.fieldKey = FWPM_CONDITION_IP_LOCAL_INTERFACE;
            nic.conditionValue.type = FWP_UINT64;
            nic.conditionValue.uint64 = &luid;
            status = add(g, plane, &nic, 1, &pending[n++]);
            if (status) break;
        }
        if (!app || plane.ipv6 != (size == 16)) continue;
        FWPM_FILTER_CONDITION0 conditions[3]{};
        UINT32 count = 0;
        if (plane.kind == Plane::App) {
            auto& c = conditions[count++];
            c.fieldKey = FWPM_CONDITION_ALE_APP_ID;
            c.conditionValue.type = FWP_BYTE_BLOB_TYPE;
            c.conditionValue.byteBlob = app;
        }
        auto& remote = conditions[count++];
        remote.fieldKey = FWPM_CONDITION_IP_REMOTE_ADDRESS;
        FWP_BYTE_ARRAY16 v6{};
        if (plane.ipv6) {
            memcpy(v6.byteArray16, address, 16);
            remote.conditionValue.type = FWP_BYTE_ARRAY16_TYPE;
            remote.conditionValue.byteArray16 = &v6;
        } else {
            UINT32 v4;
            memcpy(&v4, address, 4);
            remote.conditionValue.type = FWP_UINT32;
            remote.conditionValue.uint32 = ntohl(v4);
        }
        if (plane.kind != Plane::Packet) {
            auto& c = conditions[count++];
            c.fieldKey = FWPM_CONDITION_IP_REMOTE_PORT;
            c.conditionValue.type = FWP_UINT16;
            c.conditionValue.uint16 = port;
        }
        status = add(g, plane, conditions, count, &pending[n++]);
    }
    if (!status) status = FwpmTransactionCommit0(g.engine);
    if (status) {
        FwpmTransactionAbort0(g.engine);
        return status;
    }
    memcpy(g.permits, pending, sizeof(pending));
    g.count = n;
    return ERROR_SUCCESS;
}
}

#define API extern "C" __declspec(dllexport) DWORD WINAPI
API GuardOpen(Guard** result) {
    if (!result) return ERROR_INVALID_PARAMETER;
    *result = nullptr;
    auto* g = new (std::nothrow) Guard{};
    if (!g) return ERROR_NOT_ENOUGH_MEMORY;
    if (FAILED(CoCreateGuid(&g->layer))) { delete g; return ERROR_GEN_FAILURE; }
    FWPM_SESSION0 session{};
    session.flags = FWPM_SESSION_FLAG_DYNAMIC;
    session.txnWaitTimeoutInMSec = 4000;
    DWORD status = FwpmEngineOpen0(nullptr, RPC_C_AUTHN_WINNT, nullptr, &session, &g->engine);
    if (!status) status = FwpmTransactionBegin0(g->engine, 0);
    if (!status) status = install(*g);
    if (!status) status = FwpmTransactionCommit0(g->engine);
    if (status) {
        if (g->engine) {
            FwpmTransactionAbort0(g->engine);
            FwpmEngineClose0(g->engine);
        }
        delete g;
        return status;
    }
    *result = g;
    return ERROR_SUCCESS;
}

API GuardAllow(Guard* g, PCWSTR path, const BYTE* address, int size, int port, PCWSTR adapter) {
    if (!g || !path || !address || (size != 4 && size != 16) || port < 1 || port > 65535)
        return ERROR_INVALID_PARAMETER;
    NET_LUID luid{};
    if (adapter) {
        DWORD status = ConvertInterfaceAliasToLuid(adapter, &luid);
        if (status) return status;
        MIB_IF_ROW2 row{};
        row.InterfaceLuid = luid;
        if ((status = GetIfEntry2(&row))) return status;
        if (!luid.Value || row.InterfaceAndOperStatusFlags.HardwareInterface ||
            row.Type == IF_TYPE_SOFTWARE_LOOPBACK) return ERROR_INVALID_DATA;
    }
    FWP_BYTE_BLOB* app = nullptr;
    DWORD status = FwpmGetAppIdFromFileName0(path, &app);
    if (status) return status;
    status = replace(*g, app, address, size, static_cast<UINT16>(port), luid.Value);
    FwpmFreeMemory0(reinterpret_cast<void**>(&app));
    return status;
}

API GuardSeal(Guard* g) {
    return g ? replace(*g, nullptr, nullptr, 0, 0, 0) : ERROR_INVALID_HANDLE;
}

API GuardClose(Guard* g) {
    if (!g) return ERROR_INVALID_HANDLE;
    DWORD status = FwpmEngineClose0(g->engine);
    if (!status) delete g;
    return status;
}
