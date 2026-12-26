#pragma once
// Rdzen aplikacji bez zaleznosci od Androida: bajty z sieci -> stan kanalow, polecenia -> bajty do sieci.
// Sprawdzany na komputerze (tests/test_core.cpp). Wszystkie funkcje wolno wolac tylko z jednego watku.
#include <deque>
#include <string>
#include "channels.h"
#include "supla_proto.h"

class WearCore {
 public:
  bool begin(const char *email, const uint8_t guid[16], const uint8_t authKey[16], const char *name, const char *softVer, const char *server);
  void end();
  void feed(const uint8_t *data, int n) { in_.insert(in_.end(), data, data + n); }
  bool step(uint32_t nowMs);                 // false = zerwij polaczenie
  std::string takeOutput();                  // bajty do wyslania
  std::string snapshot() const;              // lista lokalizacji i kanalow, patrz wear_core.cpp
  // id ujemne = grupa. op = ChanOp, param = procent albo dziesiate stopnia. Pusty wynik = wyslano, inaczej powod odmowy.
  std::string command(int32_t id, int op, int param);
  SuplaProto proto;

 private:
  struct GroupView {
    SuplaChannel c;                          // grupa udajaca jeden kanal: ikona i akcje liczone tak samo jak dla kanalu
    int gate, mixed;                         // gate: GateState albo 3 = czesc otwarta, czesc zamknieta; mixed: 1 = wlaczona czesc, 2 = rozne poziomy
    ChanColor color;
    std::string state, details;
  };
  GroupView view(const SuplaGroup &g) const;
  bool member(const SuplaGroup &g, int32_t id, SuplaChannel &out) const;
  std::string groupCommand(const SuplaGroup &g, ChanOp op, int param);
  bool sendSet(int32_t id, int func, int param);
  bool hidden(int32_t id) const;
  std::string usage(const SuplaChannel &c) const;
  std::string details(const SuplaChannel &c) const;
  static int rd(void *buf, int n, void *ctx);
  static int wr(const void *buf, int n, void *ctx);
  std::deque<uint8_t> in_;
  std::string out_;
};
