// Compile with MSVC on Windows. The policy is exercised against an in-memory
// recorder. There is deliberately no link to fwpuclnt.lib or live WFP engine.
#define WIN32_LEAN_AND_MEAN
#define _WIN32_WINNT 0x0A00
#include <winsock2.h>
#include <ws2tcpip.h>
#include <windows.h>
#include <fwpmu.h>
#include <iphlpapi.h>
#include <objbase.h>
#include <cassert>
#include <cstdio>

namespace {
int denied, localOnly, peer, tun, deleted, failOn, operations, aborts, commits;
UINT64 nextId;
DWORD checkFilter(const FWPM_FILTER0* f, UINT64* id) {
    if (++operations == failOn) return ERROR_INVALID_DATA;
    const auto* c = f->filterCondition;
    if (f->action.type == FWP_ACTION_BLOCK) {
        assert(!f->numFilterConditions && !id);
        ++denied;
        return 0;
    }
    assert(f->action.type == FWP_ACTION_PERMIT && f->numFilterConditions);
    if (c->fieldKey == FWPM_CONDITION_FLAGS) {
        assert(!id && c->conditionValue.uint32 == FWP_CONDITION_FLAG_IS_LOOPBACK);
        ++localOnly;
        return 0;
    }
    assert(id);
    *id = ++nextId;
    if (c->fieldKey == FWPM_CONDITION_IP_LOCAL_INTERFACE) {
        assert(f->numFilterConditions == 1 && *c->conditionValue.uint64 == 42);
        ++tun;
    } else {
        const auto& key = f->layerKey;
        const bool ale = key == FWPM_LAYER_ALE_AUTH_CONNECT_V4 || key == FWPM_LAYER_ALE_AUTH_CONNECT_V6;
        const bool packet = key == FWPM_LAYER_OUTBOUND_IPPACKET_V4 || key == FWPM_LAYER_OUTBOUND_IPPACKET_V6;
        assert(f->numFilterConditions == (ale ? 3u : packet ? 1u : 2u));
        if (ale) { assert(c->fieldKey == FWPM_CONDITION_ALE_APP_ID); ++c; }
        assert(c->fieldKey == FWPM_CONDITION_IP_REMOTE_ADDRESS);
        if (c->conditionValue.type == FWP_UINT32) assert(c->conditionValue.uint32 == 0xc0000207);
        else assert(c->conditionValue.type == FWP_BYTE_ARRAY16_TYPE && c->conditionValue.byteArray16->byteArray16[15] == 1);
        if (!packet) {
            ++c;
            assert(c->fieldKey == FWPM_CONDITION_IP_REMOTE_PORT && c->conditionValue.uint16 == 443);
        }
        ++peer;
    }
    return 0;
}
DWORD startSession(FWPM_SESSION0* session, HANDLE* h) {
    assert(session->flags == FWPM_SESSION_FLAG_DYNAMIC);
    *h = reinterpret_cast<HANDLE>(1);
    return 0;
}
}
#define FwpmFilterAdd0(engine, f, security, id) checkFilter(f, id)
#define FwpmEngineOpen0(name, auth, identity, session, h) startSession(session, h)
#define FwpmTransactionBegin0(engine, flags) 0
#define FwpmTransactionCommit0(engine) (++commits, 0)
#define FwpmTransactionAbort0(engine) (++aborts, 0)
#define FwpmEngineClose0(engine) 0
#define FwpmSubLayerAdd0(engine, sub, security) 0
#define FwpmFilterDeleteById0(engine, id) (++deleted, 0)
#define FwpmGetAppIdFromFileName0(path, app) ERROR_INVALID_DATA
#define FwpmFreeMemory0(ptr) ((void)0)
#include "../../../native/guard.cpp"

int main() {
    Guard* g = nullptr;
    assert(GuardOpen(&g) == 0 && g);
    assert(commits == 1 && denied == 6 && localOnly == 6);
    FWP_BYTE_BLOB app{};
    BYTE v4[] = {192, 0, 2, 7};
    BYTE v6[16] = {0x20, 1, 0xd, 0xb8};
    v6[15] = 1;
    assert(replace(*g, &app, v4, 4, 443, 0) == 0 && g->count == 3 && peer == 3 && tun == 0);
    assert(replace(*g, &app, v4, 4, 443, 42) == 0 && g->count == 9 && peer == 6 && tun == 6);
    const auto oldId = g->permits[0];
    failOn = operations + 3;
    assert(replace(*g, &app, v6, 16, 443, 42) != 0 && aborts == 1 && commits == 3);
    assert(g->count == 9 && g->permits[0] == oldId);
    assert(GuardSeal(g) == 0 && g->count == 0 && deleted == 21);
    assert(replace(*g, &app, v6, 16, 443, 42) == 0 && g->count == 9);
    assert(GuardSeal(g) == 0 && !g->count);
    assert(GuardClose(g) == 0);
    puts("PASS dynamic session, IPv4/IPv6 rules, endpoint restriction, tunnel attach, transaction rollback, seal and close");
}
