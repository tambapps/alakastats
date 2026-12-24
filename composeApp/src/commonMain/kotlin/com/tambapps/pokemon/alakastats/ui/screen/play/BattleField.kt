package com.tambapps.pokemon.alakastats.ui.screen.play

import com.tambapps.pokemon.alakastats.infrastructure.showdown.ShowdownBattleLog
import com.tambapps.pokemon.alakastats.infrastructure.showdown.chatSenderId
import com.tambapps.pokemon.alakastats.infrastructure.showdown.isAppOnlyBattleLine
import com.tambapps.pokemon.alakastats.ui.composables.HTML_BRIDGE_JS
import com.tambapps.pokemon.alakastats.ui.composables.HtmlBridge
import com.tambapps.pokemon.alakastats.ui.screen.replayviewer.SHOWDOWN_CLIENT
import com.tambapps.pokemon.alakastats.ui.screen.replayviewer.SHOWDOWN_SCRIPTS
import com.tambapps.pokemon.alakastats.ui.screen.replayviewer.SHOWDOWN_STYLES
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The URL the web views give the page of [liveBattleHtml] */
const val LIVE_BATTLE_BASE_URL = "$SHOWDOWN_CLIENT/"

// the class of the page's body when the battle's log is hidden
private const val HIDE_LOG_CLASS = "hide-log"
// what the page posts once its battle exists, to be given the lines that came since it was built
private const val READY_MESSAGE = "battle-ready"
// what the page posts when its battle starts playing lines, and when it played them all
private const val ANIMATING_MESSAGE = "animating"
private const val CAUGHT_UP_MESSAGE = "caught-up"
// what the page posts, followed by the command, when one of Showdown's buttons in the log is clicked
private const val SEND_PREFIX = "send:"
// the commands of Showdown's buttons the app sends for the page, those answering the open team sheets request
private val FIELD_COMMANDS = setOf("/acceptopenteamsheets", "/rejectopenteamsheets")
// what the page posts, followed by the message as JSON (userId, name, message), when a message of the chat is clicked
private const val CHAT_MESSAGE_PREFIX = "chat-message:"

/**
 * A message of the battle's chat, as the log shows it
 * @param userId the id of its writer on Showdown
 * @param name its writer's name
 */
data class BattleChatMessage(val userId: String, val name: String, val message: String)

/**
 * Builds a page showing a battle being played with Showdown's battle engine (battle.js), as Showdown's own client
 * does: the lines received so far are played at once, without animations, then each line [LiveBattleField] adds is
 * animated as it comes. The page has no controls of Showdown: the app makes the choices. Music and sounds are off.
 *
 * Its battle and its log are side by side when the page is wide enough, the log below the battle otherwise
 * @param lines the lines of the battle so far, only those for the field (see [isAppOnlyBattleLine])
 * @param viewpoint the side to see the battle from, `p1` or `p2`, null for `p1` until known
 * @param showLog whether to show the battle's log, which [LiveBattleField.changeShowLog] then changes
 */
fun liveBattleHtml(roomId: String, lines: List<String>, viewpoint: String?, dark: Boolean, showLog: Boolean): String {
    val bodyClasses = listOfNotNull("dark".takeIf { dark }, HIDE_LOG_CLASS.takeIf { !showLog })
    return """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
${SHOWDOWN_STYLES.joinToString("\n") { """<link rel="stylesheet" href="$SHOWDOWN_CLIENT/$it">""" }}
<style>
  html, body { margin: 0; height: 100%; overflow: hidden; }
  .wrapper { display: flex; flex-direction: column; height: 100%; }
  /*
   * Under 640px, the battle scales itself down to the width of the page (autoresize), which only works when it is in
   * the flow, as on the replay site
   */
  .wrapper .battle { position: relative; top: 0; left: 0; margin: 0 auto; flex: none; }
  .wrapper .battle-log {
    position: static; flex: 1; min-height: 0; width: auto; height: auto; overflow-y: auto; margin: 4px 0 0;
    box-sizing: border-box;
  }
  body.$HIDE_LOG_CLASS .battle-log { display: none; }
  @media (min-width: 900px) {
    .wrapper { flex-direction: row; align-items: stretch; }
    .wrapper .battle { margin: 0; }
    .wrapper .battle-log { margin: 0 0 0 4px; }
  }
</style>
</head>
<body class="${bodyClasses.joinToString(" ")}">
<div class="wrapper">
  <div class="battle"></div>
  <div class="battle-log"></div>
</div>
<script type="application/json" id="battle-lines">${linesJson(lines)}</script>
${SHOWDOWN_SCRIPTS.joinToString("\n") { """<script src="$SHOWDOWN_CLIENT/$it"></script>""" }}
<script>
  $HTML_BRIDGE_JS
  // Showdown is down: without its scripts there is no field, nor its styles to rely on
  if (typeof Battle === 'undefined' || typeof jQuery === 'undefined') {
    document.body.style.cssText = 'background: ${if (dark) "#222" else "#fff"}; color: ${if (dark) "#ddd" else "#222"};'
      + ' font-family: sans-serif; text-align: center; padding: 32px 16px;';
    document.body.textContent = "Couldn't show the battle: Pokémon Showdown couldn't be reached";
    throw new Error("Showdown's scripts didn't load");
  }
  var battle = new Battle({
    ${'$'}frame: $('.battle'),
    ${'$'}logFrame: $('.battle-log'),
    id: ${JsonPrimitive(roomId)},
    log: JSON.parse(document.getElementById('battle-lines').textContent),
    isReplay: false,
    paused: true,
    autoresize: true
  });
  // mutes the music and the sound effects
  battle.setMute(true);
  // fast animations, as Showdown's "Fast" speed (replay-embed.js's)
  battle.messageShownTime = 1;
  battle.messageFadeTime = 50;
  battle.scene.updateAcceleration();
  ${viewpoint?.let { "battle.setViewpoint(${JsonPrimitive(it)});" }.orEmpty()}
  // what happened so far, at once, as Showdown's client does when joining a battle, then the lines to come animated
  battle.seekTurn(Infinity, true);
  battle.play();
  // tells the app when the field is playing lines and when it caught up, for its button skipping them
  var wasAnimating = null;
  function postAnimating() {
    var animating = !battle.atQueueEnd;
    if (animating === wasAnimating) return;
    wasAnimating = animating;
    postToApp(animating ? '$ANIMATING_MESSAGE' : '$CAUGHT_UP_MESSAGE');
  }
  battle.subscribe(postAnimating);

  // catchUp: shows the lines at once rather than animated, for those that came while the page was loading
  function addLines(lines, catchUp) {
    for (var i = 0; i < lines.length; i++) battle.add(lines[i]);
    if (catchUp) battle.seekTurn(Infinity, true);
    postAnimating();
  }
  // Showdown's buttons in the log (open team sheets) send a command, which the app sends for them
  document.addEventListener('click', function (event) {
    var button = event.target.closest && event.target.closest('button[name="send"]');
    if (!button) return;
    event.preventDefault();
    postToApp('$SEND_PREFIX' + button.value);
  });
  // a message of the chat clicked (battle.js gives its line the class chatmessage-<the writer's id>), not one of its
  // links or buttons: the app offers to hide its writer's messages or to report it
  document.addEventListener('click', function (event) {
    if (!event.target.closest || event.target.closest('a, button')) return;
    var line = event.target.closest('.battle-log .chat');
    if (!line) return;
    var userId = line.className.split(' ').filter(function (c) { return c.indexOf('chatmessage-') === 0; })
      .map(function (c) { return c.slice('chatmessage-'.length); })[0];
    // Showdown's own messages (~) have no id
    if (!userId) return;
    // the name, without the rank before it
    var username = line.querySelector('.username');
    var rank = username && username.querySelector('.groupsymbol');
    var name = username ? username.textContent.slice(rank ? rank.textContent.length : 0) : userId;
    var message = line.querySelector('em');
    postToApp('$CHAT_MESSAGE_PREFIX' + JSON.stringify({
      userId: userId, name: name, message: message ? message.textContent : ''
    }));
  });
  postToApp('$READY_MESSAGE');
  postAnimating();
</script>
</body>
</html>
"""
}

// JSON in the page: a </script> in a line (a chat message) mustn't close the tag, "<\/" being the same JSON string
private fun linesJson(lines: List<String>): String =
    Json.encodeToString(JsonArray.serializer(), JsonArray(lines.map(::JsonPrimitive))).replace("</", "<\\/")

/**
 * Shows a battle being played in an [com.tambapps.pokemon.alakastats.ui.composables.HtmlView], with [html] and
 * [bridge]: rebuilds the page when the battle starts over (the screen opening, a rejoin after a reconnection),
 * otherwise adds the new lines to its battle, keeping those that come before the page is ready
 * @param onCommand sends to the battle's room the command of one of Showdown's buttons in the log (accepting the
 * open team sheets), only those the app knows
 * @param onChatMessageClick when a message of the chat is clicked, to hide its writer's messages or report it
 */
class LiveBattleField(
    private val roomId: String,
    private val dark: Boolean,
    showLog: Boolean,
    private val onCommand: (String) -> Unit,
    private val onChatMessageClick: (BattleChatMessage) -> Unit,
) {
    /** The page to show, null until the battle's first lines */
    var html by mutableStateOf<String?>(null)
        private set
    var showLog by mutableStateOf(showLog)
        private set

    private var generation: Int? = null
    private var viewpoint: String? = null
    private var lines: List<String> = emptyList()
    // the lines the page has: those it was built with, then those added
    private var linesInPage = 0
    private var linesInHtml = 0
    private var isReady = false

    val bridge = HtmlBridge { message ->
        if (message == READY_MESSAGE) {
            // also when the platform's view loads the page again: it then has the lines it was built with
            isReady = true
            linesInPage = linesInHtml
            // what changed while it was loading, at once: a page loaded again mustn't replay the turns since
            applyShowLog()
            addNewLines(catchUp = true)
        } else if (message == ANIMATING_MESSAGE || message == CAUGHT_UP_MESSAGE) {
            isAnimating = message == ANIMATING_MESSAGE
        } else if (message.startsWith(SEND_PREFIX)) {
            message.removePrefix(SEND_PREFIX).takeIf { it in FIELD_COMMANDS }?.let(onCommand)
        } else if (message.startsWith(CHAT_MESSAGE_PREFIX)) {
            parseChatMessage(message.removePrefix(CHAT_MESSAGE_PREFIX))?.let(onChatMessageClick)
        }
    }

    // the ids of the users whose messages the field doesn't show
    private var hiddenChatUsers: Set<String> = emptySet()

    /**
     * Hides the messages of users from the chat, as Showdown's /ignore: those to come aren't given to the page, those
     * it shows are hidden
     * @param userIds the ids of all the users hidden
     */
    fun setHiddenChatUsers(userIds: Set<String>) {
        val newlyHidden = userIds - hiddenChatUsers
        hiddenChatUsers = userIds
        if (newlyHidden.isEmpty()) return
        if (isReady) {
            // the ids are only letters and digits
            val rules = newlyHidden.joinToString(" ") { ".battle-log .chatmessage-$it { display: none !important; }" }
            bridge.evaluate(
                "var hiddenChat = document.createElement('style'); hiddenChat.textContent = ${JsonPrimitive(rules)};" +
                    " document.head.appendChild(hiddenChat);"
            )
        } else if (html != null) {
            // a page being loaded can't run scripts yet: built again without their messages
            linesInHtml = lines.size
            html = liveBattleHtml(roomId, fieldLines(lines), viewpoint, dark, showLog)
        }
    }

    // the lines for the page: neither the app's only nor the messages of the users hidden
    private fun fieldLines(lines: List<String>): List<String> =
        lines.filterNot { isAppOnlyBattleLine(it) || chatSenderId(it) in hiddenChatUsers }

    private fun parseChatMessage(json: String): BattleChatMessage? = try {
        val fields = Json.parseToJsonElement(json).jsonObject
        val userId = fields["userId"]?.jsonPrimitive?.content?.takeIf { it.isNotEmpty() }
        userId?.let {
            BattleChatMessage(
                userId = it,
                name = fields["name"]?.jsonPrimitive?.content?.trim()?.ifEmpty { null } ?: it,
                message = fields["message"]?.jsonPrimitive?.content.orEmpty().trim(),
            )
        }
    } catch (_: IllegalArgumentException) {
        null
    }

    /** Whether the field is playing lines, which [skipAnimations] skips */
    var isAnimating by mutableStateOf(false)
        private set

    /** Skips the animations going on, to the battle as it is now */
    fun skipAnimations() {
        if (isReady) bridge.evaluate("battle.seekTurn(Infinity)")
    }

    fun update(log: ShowdownBattleLog) {
        lines = log.lines
        if (log.generation != generation || html == null) {
            generation = log.generation
            isReady = false
            isAnimating = false
            linesInHtml = lines.size
            linesInPage = 0
            html = liveBattleHtml(roomId, fieldLines(lines), viewpoint, dark, showLog)
        } else addNewLines()
    }

    /** Shows the battle from a side, `p1` or `p2`: the player's, once known */
    fun setViewpoint(side: String) {
        if (side == viewpoint) return
        viewpoint = side
        // the page to come is built with it; a page being loaded can't run scripts yet, and is built again
        if (isReady) bridge.evaluate("battle.setViewpoint(${JsonPrimitive(side)})")
        else if (html != null) {
            linesInHtml = lines.size
            html = liveBattleHtml(roomId, fieldLines(lines), viewpoint, dark, showLog)
        }
    }

    fun changeShowLog(show: Boolean) {
        if (show == showLog) return
        showLog = show
        applyShowLog()
    }

    private fun applyShowLog(): Unit = bridge.evaluate("document.body.classList.toggle('$HIDE_LOG_CLASS', ${!showLog})")

    private fun addNewLines(catchUp: Boolean = false) {
        if (!isReady || linesInPage >= lines.size) return
        val newLines = fieldLines(lines.subList(linesInPage, lines.size))
        linesInPage = lines.size
        if (newLines.isNotEmpty()) bridge.evaluate("addLines(${linesJson(newLines)}, $catchUp)")
    }
}
