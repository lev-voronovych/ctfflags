package ua.ctfflags.team;

import ua.ctfflags.CtfFlags;
import ua.ctfflags.config.*;
import ua.ctfflags.flag.*;
import ua.ctfflags.alliance.*;
import ua.ctfflags.network.*;


/** Дії, спільні для меню та команд /ctfteam. */
public enum TeamAction {
    REFRESH, CREATE, DISBAND, LEAVE, INVITE, ACCEPT_INVITE, DECLINE_INVITE, JOIN_REQUEST,
    ACCEPT_JOIN, DENY_JOIN, KICK, PROMOTE, DEMOTE, TRANSFER, COLOR,
    ALLY_PROPOSE, ALLY_ACCEPT, ALLY_DECLINE, ALLY_BREAK, IMPORT
}
