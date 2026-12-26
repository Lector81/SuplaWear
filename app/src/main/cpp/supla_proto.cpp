#include "supla_proto.h"
#include <string.h>
#include <stdio.h>
#include "supla_common/srpc.h"

// Wersja 29: od 21 serwer pokazuje termostaty, od 25 pompy i zrodla ciepla, od 26 zbiorniki, od 29 czujniki dymu i gazu.
// Paczki kanalow przychodza wtedy w wersji E, a ze starszego serwera (< 23) w wersji D.

static _supla_int_t cbRead(void *buf, _supla_int_t count, void *user) {
  SuplaProto *p = (SuplaProto *)user;
  return p->io_.read ? p->io_.read(buf, count, p->io_.ctx) : 0;
}

static _supla_int_t cbWrite(void *buf, _supla_int_t count, void *user) {
  SuplaProto *p = (SuplaProto *)user;
  return p->io_.write ? p->io_.write(buf, count, p->io_.ctx) : 0;
}

static void cbCall(void *srpc, unsigned _supla_int_t rrId, unsigned _supla_int_t callType, void *user,
                   unsigned char protoVersion) {
  (void)srpc; (void)rrId; (void)callType; (void)protoVersion;
  ((SuplaProto *)user)->onCall();
}

SuplaProto::SuplaProto() {}
SuplaProto::~SuplaProto() { end(); }

bool SuplaProto::begin(const SuplaProtoIO &io, const char *email, const char *password, const uint8_t guid[16],
                       const uint8_t authKey[16], const char *clientName, const char *softVer, const char *serverName) {
  end();
  io_ = io;
  ch_.clear();
  loc_.clear();
  rel_.clear();
  meter_.clear();
  grp_.clear();
  complete_ = relDone_ = grpDone_ = false;
  relNew_ = true;
  resultCode_ = 0;
  state_ = SP_REGISTERING;

  TsrpcParams params;
  srpc_params_init(&params);
  params.data_read = cbRead;
  params.data_write = cbWrite;
  params.on_remote_call_received = cbCall;
  params.user_params = this;
  srpc_ = srpc_init(&params);
  if (!srpc_) return false;
  srpc_set_proto_version(srpc_, version_);

  TCS_SuplaRegisterClient_D reg;
  memset(&reg, 0, sizeof(reg));
  snprintf(reg.Email, SUPLA_EMAIL_MAXSIZE, "%s", email ? email : "");
  snprintf(reg.Password, SUPLA_PASSWORD_MAXSIZE, "%s", password ? password : "");
  snprintf(reg.Name, SUPLA_CLIENT_NAME_MAXSIZE, "%s", clientName ? clientName : "Zegarek");
  snprintf(reg.SoftVer, SUPLA_SOFTVER_MAXSIZE, "%s", softVer ? softVer : "");
  snprintf(reg.ServerName, SUPLA_SERVER_NAME_MAXSIZE, "%s", serverName ? serverName : "");
  memcpy(reg.AuthKey, authKey, SUPLA_AUTHKEY_SIZE);
  memcpy(reg.GUID, guid, SUPLA_GUID_SIZE);
  return srpc_cs_async_registerclient_d(srpc_, &reg) != SUPLA_RESULT_FALSE;
}

void SuplaProto::end() {
  if (srpc_) {
    srpc_free(srpc_);
    srpc_ = nullptr;
  }
  state_ = SP_IDLE;
}

bool SuplaProto::iterate() {
  if (!srpc_) return false;
  return srpc_iterate_device(srpc_) != SUPLA_RESULT_FALSE;
}

void SuplaProto::pingIfNeeded(uint32_t nowMs) {
  if (!srpc_ || state_ != SP_REGISTERED) return;
  uint32_t every = (activityTimeout_ > 20 ? (activityTimeout_ - 10) : 10) * 1000UL;
  if (nowMs - lastPing_ >= every) {
    lastPing_ = nowMs;
    srpc_dcs_async_ping_server(srpc_);
  }
}

bool SuplaProto::sendAction(int32_t channelId, int actionId, const void *param, int size) {
  if (!srpc_ || state_ != SP_REGISTERED) return false;
  TCS_Action a;
  memset(&a, 0, sizeof(a));
  a.ActionId = actionId;
  a.SubjectId = channelId < 0 ? -channelId : channelId;
  a.SubjectType = channelId < 0 ? ACTION_SUBJECT_TYPE_CHANNEL_GROUP : ACTION_SUBJECT_TYPE_CHANNEL;
  a.ParamSize = size;
  if (size) memcpy(a.Param, param, size);
  return srpc_cs_async_execute_action(srpc_, &a) != SUPLA_RESULT_FALSE;
}

bool SuplaProto::requestToken() {
  return srpc_ && state_ == SP_REGISTERED && srpc_cs_async_oauth_token_request(srpc_) != SUPLA_RESULT_FALSE;
}

bool SuplaProto::executeAction(int32_t channelId, int actionId) { return sendAction(channelId, actionId, nullptr, 0); }

bool SuplaProto::shutPartially(int32_t channelId, int percent) {
  if (percent < 0 || percent > 100) return false;
  TAction_ShadingSystem_Parameters p;
  memset(&p, 0, sizeof(p));
  p.Percentage = (char)percent;
  p.Tilt = -1;   // bez zmiany pochylenia lameli
  return sendAction(channelId, ACTION_SHUT_PARTIALLY, &p, sizeof(p));
}

bool SuplaProto::setBrightness(int32_t channelId, int percent, bool rgb, bool cct) {
  if (percent < 0 || percent > 100) return false;
  TAction_RGBW_Parameters p;
  memset(&p, 0, sizeof(p));
  p.Brightness = rgb ? -1 : (char)percent;   // -1 = bez zmiany
  p.ColorBrightness = rgb ? (char)percent : -1;
  p.WhiteTemperature = cct ? -1 : 0;
  return sendAction(channelId, ACTION_SET_RGBW_PARAMETERS, &p, sizeof(p));
}

bool SuplaProto::setTemperature(int32_t channelId, bool heat, int heat100, bool cool, int cool100) {
  TAction_HVAC_Parameters p;
  memset(&p, 0, sizeof(p));                  // Mode = NOT_SET: zmienia tylko temperature zadana
  if (heat) { p.SetpointTemperatureHeat = heat100; p.Flags |= SUPLA_HVAC_VALUE_FLAG_SETPOINT_TEMP_HEAT_SET; }
  if (cool) { p.SetpointTemperatureCool = cool100; p.Flags |= SUPLA_HVAC_VALUE_FLAG_SETPOINT_TEMP_COOL_SET; }
  return p.Flags && sendAction(channelId, ACTION_HVAC_SET_PARAMETERS, &p, sizeof(p));
}

const SuplaChannel *SuplaProto::find(int32_t id) const {
  for (const SuplaChannel &c : ch_) if (c.id == id) return &c;
  return nullptr;
}

SuplaChannel *SuplaProto::upsert(int32_t id) {
  for (SuplaChannel &c : ch_) if (c.id == id) return &c;
  if (ch_.size() >= 5000) return nullptr;
  ch_.push_back(SuplaChannel());       // same zera
  ch_.back().id = id;
  return &ch_.back();
}

void SuplaProto::applyValue(int32_t id, int online, const char *value, const char *sub, int subType,
                            bool hasSubType) {
  SuplaChannel *c = upsert(id);
  if (!c) return;
  c->online = (online & SUPLA_CHANNEL_ONLINE_FLAG_ONLINE) != 0;
  static_assert(sizeof(c->value) == SUPLA_CHANNELVALUE_SIZE, "rozmiar stanu kanalu");
  memcpy(c->value, value, sizeof(c->value));
  c->sub0 = (uint8_t)sub[0];
  c->sub1 = (uint8_t)sub[1];
  memcpy(c->sub, sub, sizeof(c->sub));
  if (hasSubType) c->subType = subType;
  if (hasSubType) c->hasSensor = (subType == SUBV_TYPE_SENSOR);
  else if (c->sub0 || c->sub1) c->hasSensor = true;
  changes_++;
}

const SuplaMeter *SuplaProto::meter(int32_t id) const {
  for (const SuplaMeter &m : meter_) if (m.id == id) return &m;
  return nullptr;
}

void SuplaProto::takeExtended(int32_t id, const void *ev) {
  const TSuplaChannelExtendedValue *v = (const TSuplaChannelExtendedValue *)ev;
  SuplaMeter m;
  memset(&m, 0, sizeof(m));
  m.id = id;
  TElectricityMeter_ExtendedValue_V3 em;
  TSC_ImpulseCounter_ExtendedValue ic;
  if (srpc_evtool_extended2emextended_latest(v, &em)) {
    if (em.m_count > 0) {
      const TElectricityMeter_Measurement &x = em.m[0];
      m.hasVolt = em.measured_values & EM_VAR_VOLTAGE;
      m.hasAmp = em.measured_values & (EM_VAR_CURRENT | EM_VAR_CURRENT_OVER_65A);
      m.hasPower = em.measured_values & (EM_VAR_POWER_ACTIVE | EM_VAR_POWER_ACTIVE_KW);
      for (int i = 0; i < 3; i++) {
        m.volt[i] = x.voltage[i] / 100.0;
        m.amp[i] = x.current[i] / (em.measured_values & EM_VAR_CURRENT_OVER_65A ? 100.0 : 1000.0);
        m.power += x.power_active[i] / (em.measured_values & EM_VAR_POWER_ACTIVE_KW ? 100.0 : 100000.0);
      }
    }
  } else if (srpc_evtool_v1_extended2icextended(v, &ic)) {
    memcpy(m.unit, ic.custom_unit, sizeof(ic.custom_unit));     // m.unit jest o znak dluzsze
  } else return;                                                // inne dane, np. czas do wylaczenia
  changes_++;
  for (SuplaMeter &o : meter_) if (o.id == id) { o = m; return; }
  meter_.push_back(m);
}

template <typename Loc> void SuplaProto::takeLocation(const Loc &l) {
  unsigned n = l.CaptionSize < sizeof(l.Caption) ? l.CaptionSize : sizeof(l.Caption);
  std::string s(l.Caption, strnlen(l.Caption, n));
  changes_++;
  for (SuplaLocation &o : loc_) if (o.id == l.Id) { o.caption = s; return; }
  loc_.push_back({l.Id, s});
}

template <typename Pack> void SuplaProto::takePack(Pack &p) {
  for (int i = 0; i < p.count && i < SUPLA_CHANNELPACK_MAXCOUNT; i++) {
    auto &it = p.items[i];
    SuplaChannel *c = upsert(it.Id);
    if (!c) continue;
    c->func = it.Func;
    c->location = it.LocationID;
    unsigned n = it.CaptionSize;
    if (n > sizeof(c->caption)) n = sizeof(c->caption);
    if (n > SUPLA_CHANNEL_CAPTION_MAXSIZE) n = SUPLA_CHANNEL_CAPTION_MAXSIZE;
    if (n > 0) memcpy(c->caption, it.Caption, n);
    c->caption[n > 0 ? n - 1 : 0] = 0;
    applyValue(it.Id, it.online, it.value.value, it.value.sub_value, it.value.sub_value_type, true);
  }
  if (p.total_left <= 0) complete_ = true;
}

const SuplaGroup *SuplaProto::findGroup(int32_t id) const {
  for (const SuplaGroup &g : grp_) if (g.id == id) return &g;
  return nullptr;
}

// Inaczej niz przy powiazaniach kanalow nie ma tu znacznika poczatku listy: po zmianie nazwy przychodzi tylko ta jedna grupa.
template <typename Pack> void SuplaProto::takeGroups(const Pack &p) {
  for (int i = 0; i < p.count && i < SUPLA_CHANNELGROUP_PACK_MAXCOUNT; i++) {
    auto &it = p.items[i];
    SuplaGroup *g = const_cast<SuplaGroup *>(findGroup(it.Id));
    if (!g) {
      if (it.Id <= 0 || grp_.size() >= 1000) continue;
      grp_.push_back(SuplaGroup());
      g = &grp_.back();
      g->id = it.Id;
    }
    g->func = it.Func;
    g->location = it.LocationID;
    unsigned n = it.CaptionSize;
    if (n > sizeof(g->caption)) n = sizeof(g->caption);
    if (n > 0) memcpy(g->caption, it.Caption, n);
    g->caption[n > 0 ? n - 1 : 0] = 0;
    changes_++;
  }
}

void SuplaProto::onCall() {
  if (!srpc_) return;
  TsrpcReceivedData rd;
  memset(&rd, 0, sizeof(rd));
  if (srpc_getdata(srpc_, &rd, 0) != SUPLA_RESULT_TRUE) return;

  bool next = false;  // po paczkach danych klient prosi serwer o kolejne (jak w oficjalnym kliencie)

  switch (rd.call_id) {
    case SUPLA_SDC_CALL_VERSIONERROR:
      state_ = SP_VERSION_ERROR;
      if (rd.data.sdc_version_error && rd.data.sdc_version_error->server_version >= 19 && rd.data.sdc_version_error->server_version < version_)
        version_ = rd.data.sdc_version_error->server_version;
      break;

    case SUPLA_SC_CALL_REGISTER_CLIENT_RESULT_D: {
      TSC_SuplaRegisterClientResult_D *r = rd.data.sc_register_client_result_d;
      if (r) {
        resultCode_ = r->result_code;
        if (r->result_code == SUPLA_RESULTCODE_TRUE) {
          state_ = SP_REGISTERED;
          if (r->activity_timeout > 0) activityTimeout_ = r->activity_timeout;
        } else {
          state_ = SP_REJECTED;
        }
      }
      break;
    }

    case SUPLA_SC_CALL_CHANNELPACK_UPDATE_D:
      if (rd.data.sc_channel_pack_d) takePack(*rd.data.sc_channel_pack_d);
      next = true;
      break;

    case SUPLA_SC_CALL_CHANNELPACK_UPDATE_E:
      if (rd.data.sc_channel_pack_e) takePack(*rd.data.sc_channel_pack_e);
      next = true;
      break;

    case SUPLA_SC_CALL_CHANNEL_RELATION_PACK_UPDATE: {   // ktory kanal jest przypisany do ktorego
      TSC_SuplaChannelRelationPack *p = rd.data.sc_channel_relation_pack;
      for (int i = 0; p && i < p->count && i < SUPLA_CHANNEL_RELATION_PACK_MAXCOUNT; i++) {
        const TSC_SuplaChannelRelation &r = p->items[i];
        // Pole EOL to dwa znaczniki: 2 = poczatek listy, 1 = koniec. Po zmianie serwer przysyla cala liste jeszcze raz.
        if (relNew_ || (r.EOL & 2)) {
          rel_.clear();
          for (SuplaChannel &c : ch_) c.thermoId = 0;
        }
        relNew_ = (r.EOL & 1) != 0;
        if (r.EOL & 1) relDone_ = true;
        changes_++;
        if (!r.Id || !r.ParentId || r.Id == r.ParentId) continue;      // (0, 0) = pusta lista
        rel_.push_back({r.Id, r.ParentId, r.Type});
        if (r.Type == CHANNEL_RELATION_TYPE_MAIN_TERMOMETER)
          for (SuplaChannel &c : ch_) if (c.id == r.ParentId) c.thermoId = r.Id;
      }
      next = true;
      break;
    }

    case SUPLA_SC_CALL_CHANNEL_VALUE_UPDATE: {
      TSC_SuplaChannelValue *v = rd.data.sc_channel_value;
      if (v) applyValue(v->Id, v->online, v->value.value, v->value.sub_value, 0, false);
      next = true;
      break;
    }

    case SUPLA_SC_CALL_CHANNEL_VALUE_UPDATE_B: {
      TSC_SuplaChannelValue_B *v = rd.data.sc_channel_value_b;
      if (v) applyValue(v->Id, v->online, v->value.value, v->value.sub_value, v->value.sub_value_type, true);
      next = true;
      break;
    }

    case SUPLA_SC_CALL_CHANNELVALUE_PACK_UPDATE: {
      TSC_SuplaChannelValuePack *p = rd.data.sc_channelvalue_pack;
      if (p)
        for (int i = 0; i < p->count && i < SUPLA_CHANNELVALUE_PACK_MAXCOUNT; i++)
          applyValue(p->items[i].Id, p->items[i].online, p->items[i].value.value, p->items[i].value.sub_value, 0,
                     false);
      next = true;
      break;
    }

    case SUPLA_SC_CALL_CHANNELVALUE_PACK_UPDATE_B: {
      TSC_SuplaChannelValuePack_B *p = rd.data.sc_channelvalue_pack_b;
      if (p)
        for (int i = 0; i < p->count && i < SUPLA_CHANNELVALUE_PACK_MAXCOUNT; i++)
          applyValue(p->items[i].Id, p->items[i].online, p->items[i].value.value, p->items[i].value.sub_value,
                     p->items[i].value.sub_value_type, true);
      next = true;
      break;
    }

    case SUPLA_SC_CALL_ACTION_EXECUTION_RESULT: {
      TSC_ActionExecutionResult *r = rd.data.sc_action_execution_result;
      if (r) {
        actionResult_ = r->ResultCode;
        actionSeq_++;
      }
      break;
    }

    case SUPLA_SC_CALL_OAUTH_TOKEN_REQUEST_RESULT: {
      TSC_OAuthTokenRequestResult *r = rd.data.sc_oauth_tokenrequest_result;
      token_[0] = 0;
      if (r && r->ResultCode == SUPLA_OAUTH_RESULTCODE_SUCCESS && r->Token.TokenSize > 0 && r->Token.TokenSize <= SUPLA_OAUTH_TOKEN_MAXSIZE) {
        memcpy(token_, r->Token.Token, r->Token.TokenSize);
        token_[r->Token.TokenSize - 1] = 0;
        tokenLife_ = r->Token.ExpiresIn;
      }
      tokenSeq_++;
      break;
    }

    case SUPLA_SC_CALL_LOCATION_UPDATE:
      if (rd.data.sc_location) takeLocation(*rd.data.sc_location);
      next = true;
      break;

    case SUPLA_SC_CALL_LOCATIONPACK_UPDATE: {
      TSC_SuplaLocationPack *p = rd.data.sc_location_pack;
      for (int i = 0; p && i < p->count && i < SUPLA_LOCATIONPACK_MAXCOUNT; i++) takeLocation(p->items[i]);
      next = true;
      break;
    }

    case SUPLA_SC_CALL_CHANNELEXTENDEDVALUE_PACK_UPDATE: {
      const TSC_SuplaChannelExtendedValuePack *p = rd.data.sc_channelextendedvalue_pack;
      const unsigned head = sizeof(TSC_SuplaChannelExtendedValue) - SUPLA_CHANNELEXTENDEDVALUE_SIZE;
      unsigned end = !p ? 0 : p->pack_size < sizeof(p->pack) ? p->pack_size : sizeof(p->pack);
      TSC_SuplaChannelExtendedValue v;
      for (unsigned pos = 0, i = 0; p && i < (unsigned)p->count && pos + head <= end; i++) {
        memset(&v, 0, sizeof(v));
        memcpy(&v, p->pack + pos, head);
        if (v.value.size > SUPLA_CHANNELEXTENDEDVALUE_SIZE || v.value.size > end - pos - head) break;
        memcpy(v.value.value, p->pack + pos + head, v.value.size);
        pos += head + v.value.size;
        takeExtended(v.Id, &v.value);
      }
      next = true;
      break;
    }

    case SUPLA_SC_CALL_CHANNELGROUP_PACK_UPDATE:
      if (rd.data.sc_channelgroup_pack) takeGroups(*rd.data.sc_channelgroup_pack);
      next = true;
      break;

    case SUPLA_SC_CALL_CHANNELGROUP_PACK_UPDATE_B:
      if (rd.data.sc_channelgroup_pack_b) takeGroups(*rd.data.sc_channelgroup_pack_b);
      next = true;
      break;

    case SUPLA_SC_CALL_CHANNELGROUP_RELATION_PACK_UPDATE: {   // ktore kanaly naleza do ktorej grupy
      const TSC_SuplaChannelGroupRelationPack *p = rd.data.sc_channelgroup_relation_pack;
      for (int i = 0; p && i < p->count && i < SUPLA_CHANNELGROUP_RELATION_PACK_MAXCOUNT; i++) {
        const TSC_SuplaChannelGroupRelation &r = p->items[i];
        if (SuplaGroup *g = const_cast<SuplaGroup *>(findGroup(r.ChannelGroupID))) {
          bool has = false;
          for (int32_t m : g->members) has |= m == r.ChannelID;
          if (!has && g->members.size() < 1000) g->members.push_back(r.ChannelID);
        }
        if (r.EOL & 1) grpDone_ = true;
        changes_++;
      }
      next = true;
      break;
    }

    // Pozostale paczki (sceny...) nie sa potrzebne, ale serwer czeka na potwierdzenie.
    case SUPLA_SC_CALL_SCENE_PACK_UPDATE:
    case SUPLA_SC_CALL_SCENE_STATE_PACK_UPDATE:
    case SUPLA_SC_CALL_CHANNEL_STATE_PACK_UPDATE:
      next = true;
      break;

    default:
      break;
  }

  srpc_rd_free(&rd);
  if (next) srpc_cs_async_get_next(srpc_);
}

const char *suplaProtoResultText(int code) {
  switch (code) {
    case SUPLA_RESULTCODE_TRUE: return "OK";
    case SUPLA_RESULTCODE_REGISTRATION_DISABLED: return "Włącz dodawanie nowych smartfonów w SUPLA Cloud";
    case SUPLA_RESULTCODE_ACCESSID_NOT_ASSIGNED: return "Przypisz zegarkowi identyfikator dostępu w SUPLA Cloud";
    case SUPLA_RESULTCODE_BAD_CREDENTIALS: return "Nieprawidłowy e-mail lub serwer";
    case SUPLA_RESULTCODE_CLIENT_DISABLED: return "Zegarek jest zablokowany w SUPLA Cloud";
    case SUPLA_RESULTCODE_CLIENT_LIMITEXCEEDED: return "Przekroczony limit smartfonów na koncie";
    case SUPLA_RESULTCODE_ACCESSID_DISABLED: return "Identyfikator dostępu jest wyłączony";
    case SUPLA_RESULTCODE_AUTHKEY_ERROR: return "Usuń ten zegarek w SUPLA Cloud i połącz ponownie";
    case SUPLA_RESULTCODE_TEMPORARILY_UNAVAILABLE: return "Serwer chwilowo niedostępny";
    default: return "Serwer odrzucił rejestrację";
  }
}

static_assert(SP_ACTION_OPEN == ACTION_OPEN && SP_ACTION_CLOSE == ACTION_CLOSE && SP_ACTION_OPEN_CLOSE == ACTION_OPEN_CLOSE && SP_ACTION_STEP_BY_STEP == ACTION_STEP_BY_STEP, "ACTION_*");
