#pragma once
// Klient protokolu SUPLA (to samo, czego uzywa aplikacja na telefonie), oparty na warstwie srpc z biblioteki SuplaDevice.
// Modul nie zalezy od Arduino - transport (TLS) dostarcza kod wywolujacy przez SuplaProtoIO.
#include <stdint.h>
#include <stddef.h>
#include <string>
#include <vector>

struct SuplaLocation { int32_t id; std::string caption; };
struct SuplaRelation { int32_t child, parent; int type; };   // CHANNEL_RELATION_TYPE_*: child jest przypisany do parent
// Biezacy pomiar licznika (rozszerzona wartosc kanalu)
struct SuplaMeter {
  int32_t id;
  bool hasVolt, hasAmp, hasPower;
  double volt[3], amp[3], power;     // V, A, W (suma faz)
  char unit[10];                     // licznik impulsow: jednostka ustawiona w SUPLA, pusta = domyslna
};

struct SuplaChannel {
  int32_t id;
  int32_t location;
  int32_t func;
  bool online;
  bool hasSensor;   // serwer podal stan czujnika (sub_value)
  uint8_t value[8]; // stan kanalu (znaczenie zalezy od funkcji, patrz channels.cpp)
  uint8_t sub0;     // czujnik otwarcia: != 0 oznacza "zamkniete"
  uint8_t sub1;     // czujnik czesciowego otwarcia
  uint8_t sub[8];   // stan przypisanego kanalu; przekaznik z licznikiem: stan licznika
  int subType;      // SUBV_TYPE_*
  int32_t thermoId; // termostat: ID kanalu z pomiarem temperatury (0 = nieznany)
  char caption[96];
};

// Grupa kanalow. W calej aplikacji ma ujemny numer (-id), zeby nie pomylic jej z kanalem.
struct SuplaGroup {
  int32_t id, location, func;
  char caption[96];
  std::vector<int32_t> members;     // moga tu byc kanaly, do ktorych zegarek nie ma osobnego dostepu (func = 0)
};

struct SuplaProtoIO {
  int (*read)(void *buf, int n, void *ctx);          // >0 = bajty, -1 = brak danych, 0 = polaczenie zamkniete
  int (*write)(const void *buf, int n, void *ctx);   // liczba zapisanych bajtow, <=0 = blad
  void *ctx;
};

enum SuplaProtoState { SP_IDLE = 0, SP_REGISTERING, SP_REGISTERED, SP_REJECTED, SP_VERSION_ERROR };

class SuplaProto {
 public:
  SuplaProto();
  ~SuplaProto();

  // Rozpoczyna sesje: tworzy srpc i wysyla rejestracje klienta.
  bool begin(const SuplaProtoIO &io, const char *email, const char *password, const uint8_t guid[16],
             const uint8_t authKey[16], const char *clientName, const char *softVer, const char *serverName);
  void end();

  // Wywolywac czesto. false = polaczenie trzeba zerwac i nawiazac od nowa.
  bool iterate();
  void pingIfNeeded(uint32_t nowMs);

  // W poleceniach numer ujemny oznacza grupe
  bool executeAction(int32_t channelId, int actionId);
  // token do SUPLA Cloud, taki sam jak dostaje aplikacja na telefonie; wynik w cloudToken()
  bool requestToken();
  uint32_t tokenSeq() const { return tokenSeq_; }            // rosnie po kazdej odpowiedzi
  const char *cloudToken() const { return token_; }          // pusty = serwer odmowil
  uint32_t tokenLifetime() const { return tokenLife_; }      // sekundy
  bool setBrightness(int32_t channelId, int percent, bool rgb, bool cct);   // sciemniacz / jasnosc koloru
  bool setTemperature(int32_t channelId, bool heat, int heat100, bool cool, int cool100);   // termostat, setne czesci stopnia
  bool shutPartially(int32_t channelId, int percent);   // roleta: 0 = otwarta, 100 = zamknieta

  SuplaProtoState state() const { return state_; }
  int resultCode() const { return resultCode_; }
  uint32_t changeCounter() const { return changes_; }
  int channelCount() const { return (int)ch_.size(); }
  const std::vector<SuplaLocation> &locations() const { return loc_; }
  // serwer przyslal juz wszystkie kanaly i powiazania (starsze serwery powiazan nie maja)
  bool listComplete() const { return complete_ && (relDone_ || version_ < 21); }
  const std::vector<SuplaRelation> &relations() const { return rel_; }
  // Grupy przychodza na koncu, po kanalach. Bez grup na koncie serwer nie przysyla nic, wiec groupsDone() zostaje false.
  const std::vector<SuplaGroup> &groups() const { return grp_; }
  bool groupsDone() const { return grpDone_; }
  const SuplaGroup *findGroup(int32_t id) const;
  const SuplaMeter *meter(int32_t channelId) const;
  const SuplaChannel *channelAt(int i) const { return (i >= 0 && i < channelCount()) ? &ch_[i] : nullptr; }
  const SuplaChannel *find(int32_t id) const;

  // wynik ostatniej akcji (zwiekszany seq przy kazdym wyniku z serwera)
  uint32_t actionSeq() const { return actionSeq_; }
  int actionResult() const { return actionResult_; }
  int activityTimeout() const { return activityTimeout_; }

  void onCall();  // wewnetrzne (callback srpc)
  SuplaProtoIO io_;

 private:
  void *srpc_ = nullptr;
  SuplaProtoState state_ = SP_IDLE;
  int resultCode_ = 0;
  int activityTimeout_ = 120;
  uint32_t lastPing_ = 0;
  uint32_t changes_ = 0;
  uint32_t actionSeq_ = 0;
  int actionResult_ = 0;
  std::vector<SuplaChannel> ch_;
  std::vector<SuplaLocation> loc_;
  std::vector<SuplaRelation> rel_;
  std::vector<SuplaMeter> meter_;
  std::vector<SuplaGroup> grp_;
  bool grpDone_ = false;
  bool complete_ = false, relDone_ = false;
  bool relNew_ = true;   // nastepna paczka powiazan zaczyna pelna liste od nowa
  char token_[257] = "";
  uint32_t tokenLife_ = 0, tokenSeq_ = 0;
  int version_ = 29;   // wersja protokolu; starszy serwer odrzuca ja i podaje swoja, wtedy laczymy sie ponownie z nizsza

  bool sendAction(int32_t channelId, int actionId, const void *param, int size);

  template <typename Pack> void takePack(Pack &p);
  template <typename Pack> void takeGroups(const Pack &p);
  void takeExtended(int32_t id, const void *ev);
  SuplaChannel *upsert(int32_t id);
  template <typename Loc> void takeLocation(const Loc &l);
  void applyValue(int32_t id, int online, const char *value, const char *sub, int subType, bool hasSubType);
};

enum { SP_ACTION_OPEN = 10, SP_ACTION_CLOSE = 20, SP_ACTION_OPEN_CLOSE = 90, SP_ACTION_STEP_BY_STEP = 160 };  // = ACTION_* z proto.h

const char *suplaProtoResultText(int code);  // opis kodu rejestracji po polsku (bez znakow diakrytycznych)
