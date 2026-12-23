#include "wear_core.h"
#include <math.h>
#include <stdio.h>
#include <string.h>
#include "supla_common/proto.h"

extern "C" void serialPrintLn(const char *) {}      // dziennik biblioteki SUPLA: wylaczony

int WearCore::rd(void *buf, int n, void *ctx) {
  WearCore *c = (WearCore *)ctx;
  if (c->in_.empty()) return -1;                    // brak danych
  int k = (int)c->in_.size() < n ? (int)c->in_.size() : n;
  std::copy(c->in_.begin(), c->in_.begin() + k, (uint8_t *)buf);
  c->in_.erase(c->in_.begin(), c->in_.begin() + k);
  return k;
}
int WearCore::wr(const void *buf, int n, void *ctx) {
  ((WearCore *)ctx)->out_.append((const char *)buf, n);
  return n;
}

bool WearCore::begin(const char *email, const uint8_t guid[16], const uint8_t authKey[16], const char *name, const char *softVer, const char *server) {
  in_.clear();
  out_.clear();
  SuplaProtoIO io = {rd, wr, this};
  return proto.begin(io, email, "", guid, authKey, name, softVer, server);
}
void WearCore::end() { proto.end(); in_.clear(); out_.clear(); }

bool WearCore::step(uint32_t nowMs) {
  // jedno iterate() obsluguje najwyzej jeden pakiet; po wyczerpaniu wejscia kilka obiegow dla pakietow w kolejkach srpc
  for (int extra = 0, i = 0; extra < 6 && i < 20000; i++) {
    if (!proto.iterate()) return false;
    if (in_.empty()) extra++;
  }
  proto.pingIfNeeded(nowMs);
  return proto.iterate();
}

std::string WearCore::takeOutput() { std::string s; s.swap(out_); return s; }

static std::string clean(const char *s) {           // separatory nie moga wystapic w nazwie
  std::string r(s);
  for (char &c : r) if ((unsigned char)c < 0x20) c = ' ';
  return r;
}

// Linie rozdzielone '\n', pola '\x1f':
//   L id nazwa
//   C id lokalizacja funkcja rodzaj ikona kolor online wlaczony bramaStan poziom maSuwak maTemp temp10 maZadana zadana10 zadanaDo10 zakres tryb nazwa rodzajNazwa stan
std::string WearCore::snapshot() const {
  std::string r;
  for (const SuplaLocation &l : proto.locations()) r += "L\x1f" + std::to_string(l.id) + "\x1f" + clean(l.caption.c_str()) + "\n";
  for (int i = 0; i < proto.channelCount(); i++) {
    const SuplaChannel &c = *proto.channelAt(i);
    if (!c.func) continue;                          // kanal bez funkcji nic nie robi, aplikacja tez go nie pokazuje
    char state[64], b[256];
    ChanColor col;
    chanStateText(c, false, state, sizeof(state), col);
    ChanKind k = chanKind(c.func);
    float t = 0;
    bool hasT = chanTemperature(c, t);
    if (k == CK_HVAC && c.thermoId) { const SuplaChannel *m = proto.find(c.thermoId); hasT = m && chanTemperature(*m, t); }
    Setpoint sp = chanSetpoint(c);
    bool on = k == CK_VALVE ? !c.value[0] : k == CK_HVAC ? chanHvacMode(c) != HM_OFF : k == CK_SWITCH && chanIsOn(c);
    snprintf(b, sizeof(b), "C\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f", c.id, c.location, c.func, k,
             chanIcon(c, false), col, c.online, on, k == CK_GATE || k == CK_LOCK ? chanGateState(&c, false) : 0, chanLevel(c), chanHasSlider(c.func), hasT,
             (int)lroundf(t * 10), sp.ok, sp.lo, sp.hi, sp.dual, chanHvacMode(c));
    r += b;
    r += clean(c.caption[0] ? c.caption : chanFuncName(c.func)) + "\x1f" + chanFuncName(c.func) + "\x1f" + state + "\n";
  }
  return r;
}

std::string WearCore::command(int32_t id, int opNo, int param) {
  if (proto.state() != SP_REGISTERED) return "Brak połączenia z SUPLA";
  const SuplaChannel *c = proto.find(id);
  if (!c) return "Kanał niedostępny";
  if (opNo < OP_HOLD || opNo > OP_PROGRAM || opNo == OP_BOTH) return "Niedozwolone polecenie";
  ChanOp op = (ChanOp)opNo;
  const char *why = "";
  int action = chanAction(*c, false, op, why);
  if (!action) return why;
  bool ok;
  if (op == OP_SET && chanKind(c->func) == CK_SHUTTER) ok = proto.shutPartially(id, param);
  else if (op == OP_SET)
    ok = proto.setBrightness(id, param, c->func == SUPLA_CHANNELFNC_RGBLIGHTING, c->func == SUPLA_CHANNELFNC_DIMMER_CCT || c->func == SUPLA_CHANNELFNC_DIMMER_CCT_AND_RGB);
  else if (op == OP_TEMP) {
    Setpoint sp = chanSetpoint(*c);
    int hi = param + (sp.hi - sp.lo);               // w trybie grzanie + chlodzenie przesuwamy caly zakres
    ok = proto.setTemperature(id, !sp.cool, param * 10, sp.cool || sp.dual, (sp.dual ? hi : param) * 10);
  } else ok = proto.executeAction(id, action);
  return ok ? "" : "Nie udało się wysłać polecenia";
}
