// Test na komputerze: rdzen aplikacji (wear_core.cpp) rozmawia z udawanym serwerem SUPLA zbudowanym na tej samej bibliotece.
// Uruchomienie: tests/uruchom.sh
#include "wear_core.h"
#include "supla_common/srpc.h"
#include <map>
#include <sstream>
#include <stdlib.h>
#include <string.h>
#include <vector>
#include <fcntl.h>
#include <poll.h>
#include <unistd.h>

static int bad = 0;
static void say(const char *t, bool ok) { printf("%s: %s\n", ok ? "ok  " : "BLAD", t); bad += !ok; }

static std::string c2s, s2c;
static void *srv;
static bool reject = false;
static int locPart = 0, chPart = 0, lastAction = 0, lastId = 0, pings = 0;
static TAction_HVAC_Parameters hvac;
static TAction_ShadingSystem_Parameters shade;
static char softVer[64];

static _supla_int_t sRead(void *b, _supla_int_t n, void *) {
  if (c2s.empty()) return -1;
  int k = std::min((int)c2s.size(), (int)n); memcpy(b, c2s.data(), k); c2s.erase(0, k); return k;
}
static _supla_int_t sWrite(void *b, _supla_int_t n, void *) { s2c.append((char *)b, n); return n; }

static void sendLocations(int part) {
  auto *p = (TSC_SuplaLocationPack *)calloc(1, sizeof(TSC_SuplaLocationPack));
  const char *names[] = {"Parter", "Piętro\nII", "Ogród"};
  p->count = part ? 1 : 2; p->total_left = part ? 0 : 1;
  for (int i = 0; i < p->count; i++) {
    int k = part * 2 + i; p->items[i].Id = 10 + k; snprintf(p->items[i].Caption, sizeof(p->items[i].Caption), "%s", names[k]);
    p->items[i].CaptionSize = strlen(names[k]) + 1;
  }
  srpc_sc_async_locationpack_update(srv, p); free(p);
}
static const int TOTAL = 73;
static void sendChannels(int part) {      // kilka paczek po 20, wiecej niz limit panelu Supla Watch
  auto *p = (TSC_SuplaChannelPack_E *)calloc(1, sizeof(TSC_SuplaChannelPack_E));
  int from = part * SUPLA_CHANNELPACK_MAXCOUNT;
  for (int k = from; k < TOTAL && p->count < SUPLA_CHANNELPACK_MAXCOUNT; k++) {
    auto &c = p->items[p->count++];
    c.Id = 100 + k; c.LocationID = 10 + k % 3; c.online = 1; c.Func = 140;
    std::string n = "Lampa " + std::to_string(k);
    if (k == 0) { c.Func = 20; n = "Brama"; c.value.sub_value[0] = 1; c.value.sub_value_type = SUBV_TYPE_SENSOR; }
    if (k == 1) { c.Func = 420; n = "Ogrzewanie"; auto *v = (THVACValue *)c.value.value; v->IsOn = 1; v->Mode = 2; v->SetpointTemperatureHeat = 2150; v->Flags = SUPLA_HVAC_VALUE_FLAG_SETPOINT_TEMP_HEAT_SET | SUPLA_HVAC_VALUE_FLAG_HEATING; }
    if (k == 2) { c.Func = 40; n = "Salon"; double t = 20.84; memcpy(c.value.value, &t, 8); }
    if (k == 3) { c.Func = 110; n = ""; c.value.value[0] = 40; }
    if (k == 4) { c.Func = 0; n = "bez funkcji"; }
    if (k == 5) { c.online = 0; }
    if (k == 6) { c.Func = 60; n = "Czujnik wjazdu"; c.value.value[0] = 1; }
    snprintf(c.Caption, sizeof(c.Caption), "%s", n.c_str()); c.CaptionSize = n.size() + 1;
  }
  p->total_left = std::max(0, TOTAL - from - (int)p->count);
  srpc_sc_async_channelpack_update_e(srv, p); free(p);
}
static void sCall(void *s, unsigned _supla_int_t, unsigned _supla_int_t, void *, unsigned char) {
  TsrpcReceivedData rd; memset(&rd, 0, sizeof(rd));
  if (srpc_getdata(s, &rd, 0) != SUPLA_RESULT_TRUE) return;
  if (rd.call_id == SUPLA_CS_CALL_REGISTER_CLIENT_D) {
    snprintf(softVer, sizeof(softVer), "%s", rd.data.cs_register_client_d->SoftVer);
    TSC_SuplaRegisterClientResult_D r; memset(&r, 0, sizeof(r));
    r.result_code = reject ? SUPLA_RESULTCODE_ACCESSID_NOT_ASSIGNED : SUPLA_RESULTCODE_TRUE; r.activity_timeout = 120; r.version = 29; r.version_min = 1;
    srpc_sc_async_registerclient_result_d(s, &r);
    if (!reject) { locPart = chPart = 0; sendLocations(locPart++); }
  } else if (rd.call_id == SUPLA_CS_CALL_GET_NEXT) {      // jak prawdziwy serwer: kolejna porcja dopiero po potwierdzeniu
    if (locPart < 2) sendLocations(locPart++);
    else if (chPart * SUPLA_CHANNELPACK_MAXCOUNT < TOTAL) sendChannels(chPart++);
    else if (chPart < 100) {
      chPart = 100;
      auto *rp = (TSC_SuplaChannelRelationPack *)calloc(1, sizeof(TSC_SuplaChannelRelationPack));
      rp->count = 1; rp->items[0].Id = 102; rp->items[0].ParentId = 101; rp->items[0].Type = CHANNEL_RELATION_TYPE_MAIN_TERMOMETER; rp->items[0].EOL = 1;
      srpc_sc_async_channel_relation_pack_update(s, rp); free(rp);
    }
  } else if (rd.call_id == SUPLA_CS_CALL_EXECUTE_ACTION) {
    lastAction = rd.data.cs_action->ActionId; lastId = rd.data.cs_action->SubjectId;
    if (lastAction == ACTION_HVAC_SET_PARAMETERS) memcpy(&hvac, rd.data.cs_action->Param, sizeof(hvac));
    if (lastAction == ACTION_SHUT_PARTIALLY) memcpy(&shade, rd.data.cs_action->Param, sizeof(shade));
  } else if (rd.call_id == SUPLA_DCS_CALL_PING_SERVER) pings++;
  srpc_rd_free(&rd);
}
static bool gateClosed = true, lampOn = false;
static void onAction() {                    // tryb serwera: urzadzenia naprawde zmieniaja stan
  TSC_SuplaChannelValue_B v; memset(&v, 0, sizeof(v)); v.Id = lastId; v.online = 1;
  if (lastId == 100) { gateClosed = !gateClosed; v.value.sub_value[0] = gateClosed; v.value.sub_value_type = SUBV_TYPE_SENSOR; }
  else if (lastAction == ACTION_TURN_ON || lastAction == ACTION_TURN_OFF) v.value.value[0] = lastAction == ACTION_TURN_ON;
  else return;
  srpc_sc_async_channel_value_update_b(srv, &v);
}
// Serwer na wejsciu i wyjsciu programu; TLS dodaje socat (tests/ekrany.sh)
static int serve() {
  fcntl(0, F_SETFL, fcntl(0, F_GETFL) | O_NONBLOCK);
  fprintf(stderr, "polaczenie\n");
  for (;;) {
    char b[4096];
    pollfd p = {0, POLLIN, 0};
    poll(&p, 1, 50);
    int n = (int)read(0, b, sizeof(b));
    if (n == 0) { fprintf(stderr, "koniec\n"); return 0; }
    if (n > 0) c2s.append(b, n);
    lastAction = 0;
    for (int i = 0; i < 10; i++) srpc_iterate_device(srv);
    if (lastAction) { fprintf(stderr, "akcja %d kanal %d\n", lastAction, lastId); onAction(); for (int i = 0; i < 10; i++) srpc_iterate_device(srv); }
    while (!s2c.empty()) { int w = (int)write(1, s2c.data(), s2c.size()); if (w <= 0) return 1; s2c.erase(0, w); }
  }
}

static void pump(WearCore &c, uint32_t now = 1000, int chunk = 333) {
  for (int i = 0; i < 60; i++) {
    c2s += c.takeOutput();
    for (int k = 0; k < 40; k++) srpc_iterate_device(srv);
    std::string s = s2c.substr(0, chunk); s2c.erase(0, s.size());      // siec dzieli dane w dowolnych miejscach
    c.feed((const uint8_t *)s.data(), (int)s.size());
    if (!c.step(now)) { say("step", false); return; }
    if (s2c.size()) i = 0;
  }
}
static std::vector<std::vector<std::string>> parse(const std::string &s) {
  std::vector<std::vector<std::string>> r; std::stringstream in(s); std::string l, f;
  while (std::getline(in, l)) { std::vector<std::string> v; std::stringstream li(l); while (std::getline(li, f, '\x1f')) v.push_back(f); if (l.back() == '\x1f') v.push_back(""); r.push_back(v); }
  return r;
}
static std::vector<std::string> row(WearCore &c, const char *id) { for (auto &v : parse(c.snapshot())) if (v[0] == "C" && v[1] == id) return v; return std::vector<std::string>(22); }

int main(int argc, char **argv) {
  TsrpcParams sp; srpc_params_init(&sp); sp.data_read = sRead; sp.data_write = sWrite; sp.on_remote_call_received = sCall;
  srv = srpc_init(&sp); srpc_set_proto_version(srv, 29);
  if (argc > 1 && !strcmp(argv[1], "serwer")) return serve();
  uint8_t g[16] = {1}, k[16] = {2};
  WearCore c;
  say("start", c.begin("ja@example.com", g, k, "Zegarek", "SuplaWear 1.0", "svr1.supla.org"));
  say("przed rejestracja polecenie odrzucone", !c.command(100, OP_HOLD, 0).empty());
  pump(c);
  say("zarejestrowany", c.proto.state() == SP_REGISTERED && !strcmp(softVer, "SuplaWear 1.0"));
  say("lista kompletna, 73 kanaly z kilku paczek", c.proto.listComplete() && c.proto.channelCount() == TOTAL);
  auto rows = parse(c.snapshot());
  int nl = 0, nc = 0; bool cols = true; std::map<std::string, std::string> loc;
  for (auto &v : rows) { if (v[0] == "L") { nl++; loc[v[1]] = v[2]; } else { nc++; cols &= v.size() == 22; } }
  say("3 lokalizacje, nazwa bez znakow sterujacych", nl == 3 && loc["10"] == "Parter" && loc["11"] == "Piętro II" && loc["12"] == "Ogród");
  say("kanal bez funkcji pominiety, 22 pola w kazdym wierszu", nc == TOTAL - 1 && cols);
  auto b = row(c, "100"); say("brama: lokalizacja, rodzaj, zamknieta", b[2] == "10" && b[4] == "1" && b[9] == "1" && b[19] == "Brama" && b[21] == "Zamknięta");
  auto h = row(c, "101"); say("termostat: pomiar z przypisanego termometru i zadana", h[12] == "1" && h[13] == "208" && h[14] == "1" && h[15] == "215" && h[18] == "1" && h[21] == "Grzeje");
  auto r = row(c, "103"); say("roleta bez nazwy: nazwa rodzaju, 40%", r[19] == "Roleta" && r[10] == "40" && r[11] == "1");
  say("kanal offline", row(c, "105")[7] == "0" && row(c, "105")[21] == "Offline");
  say("termometr", row(c, "102")[21] == "20,8 °C" && row(c, "102")[4] == "0");

  say("brama: impuls", c.command(100, OP_HOLD, 0).empty()); pump(c); say("serwer dostal OPEN_CLOSE", lastAction == ACTION_OPEN_CLOSE && lastId == 100);
  lastAction = 0; say("zamykanie zamknietej bramy zatrzymane", !c.command(100, OP_B, 0).empty()); pump(c); say("nic nie wyslano", lastAction == 0);
  c.command(103, OP_SET, 70); pump(c); say("roleta 70%", lastAction == ACTION_SHUT_PARTIALLY && shade.Percentage == 70 && shade.Tilt == -1);
  c.command(103, OP_STOP, 0); pump(c); say("roleta stop", lastAction == ACTION_STOP);
  c.command(101, OP_TEMP, 225); pump(c); say("termostat 22,5", lastAction == ACTION_HVAC_SET_PARAMETERS && hvac.SetpointTemperatureHeat == 2250 && hvac.Flags == SUPLA_HVAC_VALUE_FLAG_SETPOINT_TEMP_HEAT_SET);
  c.command(107, OP_HOLD, 0); pump(c); say("swiatlo: wlacz", lastAction == ACTION_TURN_ON && lastId == 107);
  lastAction = 0;
  say("czujnika, kanalu offline i nieznanego nie da sie sterowac", !c.command(106, OP_HOLD, 0).empty() && !c.command(105, OP_HOLD, 0).empty() && !c.command(9999, OP_HOLD, 0).empty() && !c.command(107, 77, 0).empty());
  pump(c); say("nic nie wyslano (2)", lastAction == 0);

  uint32_t before = c.proto.changeCounter();
  TSC_SuplaChannelValue_B v; memset(&v, 0, sizeof(v)); v.Id = 100; v.online = 1; v.value.sub_value_type = SUBV_TYPE_SENSOR;
  srpc_sc_async_channel_value_update_b(srv, &v); pump(c);
  say("zmiana stanu na zywo", c.proto.changeCounter() > before && row(c, "100")[21] == "Otwarta");
  pump(c, 200000); say("ping", pings >= 1);

  c.end(); c2s.clear(); s2c.clear(); srpc_free(srv); srv = srpc_init(&sp); srpc_set_proto_version(srv, 29);
  say("ponowne polaczenie", c.begin("ja@example.com", g, k, "Zegarek", "SuplaWear 1.0", "svr1.supla.org") && c.proto.channelCount() == 0 && !c.proto.listComplete());
  pump(c); say("lista po ponownym polaczeniu", c.proto.listComplete() && c.proto.channelCount() == TOTAL);
  c.end(); c2s.clear(); s2c.clear(); srpc_free(srv); srv = srpc_init(&sp); srpc_set_proto_version(srv, 29); reject = true;
  c.begin("ja@example.com", g, k, "Zegarek", "SuplaWear 1.0", "svr1.supla.org"); pump(c);
  say("brak identyfikatora dostepu: czytelny powod", c.proto.state() == SP_REJECTED && strstr(suplaProtoResultText(c.proto.resultCode()), "identyfikator dostępu"));
  srpc_free(srv);
  printf(bad ? "BLEDOW: %d\n" : "wszystko dobrze\n", bad);
  return bad != 0;
}
