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
//   C id lokalizacja funkcja rodzaj ikona kolor online wlaczony bramaStan poziom maSuwak maTemp temp10 maZadana zadana10 zadanaDo10 zakres tryb nazwa rodzajNazwa stan zuzycie szczegoly
// zuzycie = odczyt licznika przypisanego do przekaznika, szczegoly = pomiary i stany przypisanych kanalow, wiersze rozdzielone '\x1e'
static std::string number(double v, int dec) {
  char b[40];
  snprintf(b, sizeof(b), "%.*f", dec, v);
  for (char &c : b) if (c == '.') c = ',';
  return b;
}
static std::string amount(double v, const std::string &unit) { return number(v, v < 10 ? 2 : v < 10000 ? 1 : 0) + " " + unit; }

static bool isCounter(int f) {
  return f == SUPLA_CHANNELFNC_IC_ELECTRICITY_METER || f == SUPLA_CHANNELFNC_IC_GAS_METER || f == SUPLA_CHANNELFNC_IC_WATER_METER || f == SUPLA_CHANNELFNC_IC_HEAT_METER;
}
static std::string counterText(const uint8_t *value, int func, const SuplaMeter *m) {
  uint64_t n;
  memcpy(&n, value, sizeof(n));      // TSC_ImpulseCounter_Value: * 0,001
  std::string unit = m && m->unit[0] ? clean(m->unit) : func == SUPLA_CHANNELFNC_IC_ELECTRICITY_METER ? "kWh" : func == SUPLA_CHANNELFNC_IC_HEAT_METER ? "GJ" : "m³";
  return amount(n / 1000.0, unit);
}

// Kanal przypisany do innego nie ma wlasnej pozycji, o ile ten glowny jest na liscie. Termostat podrzedny zostaje: mozna nim sterowac.
bool WearCore::hidden(int32_t id) const {
  for (const SuplaRelation &r : proto.relations()) {
    if (r.child != id || r.type == CHANNEL_RELATION_TYPE_MASTER_THERMOSTAT) continue;
    const SuplaChannel *p = proto.find(r.parent);
    if (p && p->func) return true;
  }
  return false;
}

// Odczyt licznika przypisanego do przekaznika
std::string WearCore::usage(const SuplaChannel &c) const {
  if (!c.online || chanKind(c.func) != CK_SWITCH) return "";
  if (c.subType == SUBV_TYPE_ELECTRICITY_MEASUREMENTS) {
    uint32_t e;
    memcpy(&e, c.sub + 1, 4);        // TElectricityMeter_Value: flagi, energia * 0,01 kWh
    return amount(e / 100.0, "kWh");
  }
  if (c.subType != SUBV_TYPE_IC_MEASUREMENTS) return "";
  for (const SuplaRelation &r : proto.relations())
    if (r.parent == c.id && r.type == CHANNEL_RELATION_TYPE_METER)
      if (const SuplaChannel *m = proto.find(r.child)) return counterText(c.sub, m->func, proto.meter(m->id));
  return "";                         // bez kanalu licznika nie wiadomo, w jakich jednostkach
}

static void line(std::string &r, const std::string &s) { if (!s.empty()) r += (r.empty() ? "" : "\x1e") + s; }

static void measurements(std::string &r, const SuplaMeter *m) {
  if (!m) return;
  auto phases = [&](const double *v, int dec, const char *unit) {   // tylko fazy pod napieciem; jednofazowy pokazuje jedna wartosc
    std::string t;
    for (int i = 0; i < 3; i++) if (m->hasVolt ? m->volt[i] > 0 : i == 0 || v[i] > 0) t += (t.empty() ? "" : " / ") + number(v[i], dec);
    return t.empty() ? t : t + " " + unit;
  };
  if (m->hasPower) line(r, fabs(m->power) >= 10000 ? "Moc " + number(m->power / 1000, 2) + " kW" : "Moc " + number(m->power, fabs(m->power) < 10 ? 1 : 0) + " W");
  std::string v = m->hasVolt ? phases(m->volt, 0, "V") : "", a = m->hasAmp ? phases(m->amp, 2, "A") : "";
  bool single = v.find('/') == std::string::npos && a.find('/') == std::string::npos;
  if (single && !v.empty() && !a.empty()) line(r, v + ", " + a);
  else { line(r, v); line(r, a); }
}

std::string WearCore::details(const SuplaChannel &c) const {
  std::string r;
  if (c.func == SUPLA_CHANNELFNC_ELECTRICITY_METER && c.online) measurements(r, proto.meter(c.id));
  for (const SuplaRelation &l : proto.relations()) {
    if (l.parent != c.id) continue;
    const SuplaChannel *k = proto.find(l.child);
    if (!k || !k->func) continue;
    char state[64];
    ChanColor col;
    chanStateText(*k, false, state, sizeof(state), col);
    std::string s = k->online ? state : "offline";
    const char *aux = nullptr;
    switch (l.type) {
      case CHANNEL_RELATION_TYPE_METER:
        if (!k->online) line(r, "Licznik: offline");
        else if (k->func == SUPLA_CHANNELFNC_ELECTRICITY_METER) measurements(r, proto.meter(k->id));
        break;
      case CHANNEL_RELATION_TYPE_AUX_THERMOMETER_FLOOR: aux = "Podłoga"; break;
      case CHANNEL_RELATION_TYPE_AUX_THERMOMETER_WATER: aux = "Woda"; break;
      case CHANNEL_RELATION_TYPE_AUX_THERMOMETER_GENERIC_HEATER: aux = "Grzejnik"; break;
      case CHANNEL_RELATION_TYPE_AUX_THERMOMETER_GENERIC_COOLER: aux = "Chłodnica"; break;
      case CHANNEL_RELATION_TYPE_PUMP_SWITCH:
      case CHANNEL_RELATION_TYPE_HEAT_OR_COLD_SOURCE_SWITCH: {
        const char *n = l.type == CHANNEL_RELATION_TYPE_PUMP_SWITCH ? "Pompa" : "Źródło ciepła";
        if (!k->online) line(r, std::string(n) + ": offline");
        else if (chanIsOn(*k)) line(r, std::string(n) + (l.type == CHANNEL_RELATION_TYPE_PUMP_SWITCH ? " pracuje" : " włączone"));
        break;
      }
      case CHANNEL_RELATION_TYPE_DEFAULT:                      // np. czujnik zalania zaworu, czujnik okna termostatu, poziomy zbiornika
        if (!s.empty() && k->func != SUPLA_CHANNELFNC_ACTIONTRIGGER) line(r, clean(k->caption[0] ? k->caption : chanFuncName(k->func)) + ": " + s);
        break;
      default: break;                                          // czujniki otwarcia i glowny termometr widac w stanie kanalu
    }
    if (aux && !s.empty()) line(r, std::string(aux) + ": " + s);
  }
  return r;
}

// Kanal grupy z funkcja grupy: kanal bez osobnego dostepu ma tylko stan, bez nazwy i funkcji. false = serwer nie podal stanu.
bool WearCore::member(const SuplaGroup &g, int32_t id, SuplaChannel &m) const {
  const SuplaChannel *c = proto.find(id);
  if (!c) return false;
  m = *c;
  if (!m.func) { m.func = g.func; m.caption[0] = 0; }
  return true;
}

// Stan grupy z ostatnich stanow jej kanalow ("Włączone 3 z 5"). Kanaly offline licza sie do calosci, ale nie do srednich.
WearCore::GroupView WearCore::view(const SuplaGroup &g) const {
  GroupView v = {SuplaChannel(), 0, 0, CC_GREY, "", ""};
  v.c.id = -g.id; v.c.func = g.func; v.c.location = g.location;
  ChanKind k = chanKind(g.func);
  int all = (int)g.members.size(), online = 0, on = 0, open = 0, closed = 0, odd = 0, known = 0, sum = 0, lo = 101, hi = -1;
  for (int32_t id : g.members) {
    SuplaChannel m;
    if (!member(g, id, m)) { line(v.details, std::string(chanFuncName(g.func)) + ": offline"); continue; }
    char state[64];
    ChanColor col;
    chanStateText(m, false, state, sizeof(state), col);
    std::string name = clean(m.caption[0] ? m.caption : chanFuncName(m.func));
    line(v.details, !m.online ? name + ": offline" : state[0] ? name + ": " + state : name);
    if (!m.online) continue;
    online++;
    if (k == CK_GATE || k == CK_LOCK) {
      GateState s = chanGateState(&m, false);
      open += s == GS_OPEN || s == GS_PARTIAL; closed += s == GS_CLOSED; odd += s != GS_OPEN && s != GS_CLOSED;
    }
    if (k == CK_SWITCH) on += chanIsOn(m);
    if (k == CK_VALVE) on += !m.value[0];
    int p = chanLevel(m);
    if (p >= 0) { known++; sum += p; if (p < lo) lo = p; if (p > hi) hi = p; closed += k == CK_SHUTTER && p == 100; open += k == CK_SHUTTER && p == 0; }
  }
  v.c.online = online > 0;
  int avg = known ? (sum + known / 2) / known : -1;
  if (known && lo != hi) { v.mixed |= 2; avg = avg < 1 ? 1 : avg > 99 ? 99 : avg; }
  if (chanHasSlider(g.func)) v.c.value[0] = v.c.value[1] = (uint8_t)(int8_t)avg;
  if (!online) { v.state = "Offline"; return v; }
  auto part = [&](const char *t, int n) { return n == all ? std::string(t) : std::string(t) + " " + std::to_string(n) + " z " + std::to_string(all); };
  switch (k) {
    case CK_GATE:
    case CK_LOCK:
      v.c.hasSensor = open || closed;
      v.c.sub0 = !open;
      if (k == CK_GATE) v.gate = odd ? GS_UNKNOWN : !open ? GS_CLOSED : !closed ? GS_OPEN : 3;
      v.color = open ? CC_RED : closed == all ? CC_GREEN : CC_GREY;
      v.state = open ? part("Otwarte", open) : closed ? part("Zamknięte", closed) : "";
      break;
    case CK_SWITCH:
      if (!chanHasSlider(g.func)) v.c.value[0] = on > 0;
      else if (g.func != SUPLA_CHANNELFNC_RGBLIGHTING) v.c.value[1] = on > 0;       // sam kolor tez liczy sie jako wlaczony
      v.mixed |= on > 0 && on < online;
      v.color = on ? CC_YELLOW : CC_GREY;
      v.state = on ? part("Włączone", on) : "Wyłączone";
      break;
    case CK_VALVE:
      v.c.value[0] = on ? 0 : 100;
      v.mixed |= on > 0 && on < online;
      v.color = on ? CC_GREEN : CC_ORANGE;
      v.state = on ? part("Otwarte", on) : "Zamknięte";
      break;
    case CK_SHUTTER:
      v.color = !known ? CC_GREY : closed == known ? CC_GREEN : open == known ? CC_CYAN : CC_ORANGE;
      v.state = !known ? "Pozycja nieznana" : closed ? part("Zamknięte", closed) : open == known ? part("Otwarte", open)
                : (lo == hi ? "Zamknięte " : "Zamknięte średnio ") + std::to_string(avg) + "%";
      break;
    default: break;
  }
  return v;
}

std::string WearCore::snapshot() const {
  std::string r;
  for (const SuplaLocation &l : proto.locations()) r += "L\x1f" + std::to_string(l.id) + "\x1f" + clean(l.caption.c_str()) + "\n";
  // Grupy: te same pola co kanal, numer ujemny, w polu trybu mixed. Dopiero gdy wiadomo, co do nich nalezy.
  if (proto.groupsDone()) for (const SuplaGroup &g : proto.groups()) {
    ChanKind k = chanKind(g.func);
    if (g.members.empty() || k == CK_READONLY) continue;
    GroupView v = view(g);
    bool on = k == CK_VALVE ? !v.c.value[0] : k == CK_SWITCH && chanIsOn(v.c);
    char b[256];
    snprintf(b, sizeof(b), "G\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f%d\x1f" "0\x1f" "0\x1f" "0\x1f" "0\x1f" "0\x1f" "0\x1f%d\x1f", -g.id, g.location, g.func, k, chanIcon(v.c, false), v.color,
             v.c.online, on && v.c.online, v.gate, chanLevel(v.c), chanHasSlider(g.func), v.mixed);
    r += b;
    r += clean(g.caption[0] ? g.caption : chanFuncName(g.func)) + "\x1f" + chanFuncName(g.func) + "\x1f" + v.state + "\x1f\x1f" + v.details + "\n";
  }
  for (int i = 0; i < proto.channelCount(); i++) {
    const SuplaChannel &c = *proto.channelAt(i);
    if (!c.func || hidden(c.id)) continue;          // kanal bez funkcji nic nie robi, aplikacja tez go nie pokazuje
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
    r += clean(c.caption[0] ? c.caption : chanFuncName(c.func)) + "\x1f" + chanFuncName(c.func) + "\x1f" + (isCounter(c.func) && c.online ? counterText(c.value, c.func, proto.meter(c.id)) : state) + "\x1f" + usage(c) + "\x1f" + details(c) + "\n";
  }
  return r;
}

bool WearCore::sendSet(int32_t id, int func, int param) {
  if (chanKind(func) == CK_SHUTTER) return proto.shutPartially(id, param);
  return proto.setBrightness(id, param, func == SUPLA_CHANNELFNC_RGBLIGHTING, func == SUPLA_CHANNELFNC_DIMMER_CCT || func == SUPLA_CHANNELFNC_DIMMER_CCT_AND_RGB);
}

std::string WearCore::groupCommand(const SuplaGroup &g, ChanOp op, int param) {
  const char *why = "", *failed = "Nie udało się wysłać polecenia";
  GroupView v = view(g);
  if (!v.c.online) return "urządzenia offline";
  // Bramy: impuls tylko do tych, ktorych stan ma sie zmienic. Celowo nie ACTION_OPEN / ACTION_CLOSE: serwer sprawdza po nich czujnik
  // co minute i ponawia do 5 razy, wiec brama zamykajaca sie sama otwieralaby sie od nowa.
  if (chanKind(g.func) == CK_GATE && op != OP_HOLD) {
    if (op != OP_A && op != OP_B) return "niedozwolone polecenie";
    if (v.gate == GS_UNKNOWN) return "stan nieznany, nic nie wysłano";
    if (v.gate == (op == OP_A ? GS_OPEN : GS_CLOSED)) return op == OP_A ? "już otwarte" : "już zamknięte";
    if (v.gate == 3) {
      std::vector<int32_t> to;
      for (int32_t id : g.members) {
        SuplaChannel m;
        if (!member(g, id, m) || !m.online || chanGateState(&m, false) != (op == OP_A ? GS_CLOSED : GS_OPEN)) continue;
        if (!proto.find(id)->func) return "Brak osobnego dostępu do bramy z grupy";
        to.push_back(id);
      }
      for (int32_t id : to) if (!proto.executeAction(id, ACTION_OPEN_CLOSE)) return failed;
      return "";
    }
    op = OP_HOLD;                            // wszystkie w tym samym stanie: jedno polecenie dla grupy
  }
  int action = chanAction(v.c, false, op, why);
  if (!action) return why;
  return (op == OP_SET ? sendSet(-g.id, g.func, param) : proto.executeAction(-g.id, action)) ? "" : failed;
}

std::string WearCore::command(int32_t id, int opNo, int param) {
  if (proto.state() != SP_REGISTERED) return "Brak połączenia z SUPLA";
  if (opNo < OP_HOLD || opNo > OP_PROGRAM || opNo == OP_BOTH) return "Niedozwolone polecenie";
  ChanOp op = (ChanOp)opNo;
  if (id < 0) {
    const SuplaGroup *g = proto.findGroup(-id);
    return g ? groupCommand(*g, op, param) : "Grupa niedostępna";
  }
  const SuplaChannel *c = proto.find(id);
  if (!c) return "Kanał niedostępny";
  const char *why = "";
  int action = chanAction(*c, false, op, why);
  if (!action) return why;
  bool ok;
  if (op == OP_SET) ok = sendSet(id, c->func, param);
  else if (op == OP_TEMP) {
    Setpoint sp = chanSetpoint(*c);
    int hi = param + (sp.hi - sp.lo);               // w trybie grzanie + chlodzenie przesuwamy caly zakres
    ok = proto.setTemperature(id, !sp.cool, param * 10, sp.cool || sp.dual, (sp.dual ? hi : param) * 10);
  } else ok = proto.executeAction(id, action);
  return ok ? "" : "Nie udało się wysłać polecenia";
}
