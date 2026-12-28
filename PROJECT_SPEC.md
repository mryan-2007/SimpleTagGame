SimpleTag | Decisions from Rounds 1–10
Repository: SimpleTagGame

1. GAME SCOPE AND DEVELOPMENT

- Lightweight Android camera laser tag for the Redmi A5 and budget phones.
- No ARCore or required gyroscope.
- Prioritize multiplayer for 2–4 players on the same Wi-Fi network.
- First release: Team Elimination, one life per player.
- Defer solo play, drones and cooperative survival waves.
- Use Codex CLI in Termux and the GitHub repository SimpleTagGame.
- Build the APK with GitHub Actions and download it automatically to the phone.
- Prepare development prompts after planning is complete.

2. PLAYER IDENTIFICATION AND HITS

- Support single-colored patches, armbands and registered clothing.
- The host registers every player and decides patch quantity and placement.
- Allow camera capture, gallery upload, adjustable cropping and multiple
  samples per player, including different clothing colors and patterns.
- Ignore secondary stripes or bands on single-colored patches.
- Automatically reject registrations that look too similar.
- Only visible registered patches or clothing count as hit zones.
- Check a small circular area at the center of the crosshair.
- Favor an occasional missed hit over a false hit.
- Show a player's name only when aiming directly at their registered
  patch or clothing. Change the crosshair color only after a successful hit.
- Support indoor and outdoor play in adequate light. Keep the range within
  what ordinary phone cameras can detect quickly and reliably.
- Test through direct gameplay. No separate detection testing mode.
- Defer two-color patches, AI and spatial tracking.

3. CAMERA AND AIMING

- Landscape only, 720p rear camera and a fixed central crosshair.
- Normal 1× view and 2× and 3× scopes.
- Use camera stabilization when supported.
- Include an optional flashlight button.
- Provide performance presets and advanced customization.

4. MULTIPLAYER AND LOBBY

- Run the server inside the host's APK.
- Enter a nickname each session. Join with a four-character room code.
- Require host approval. The host assigns teams manually.
- No text or voice chat. No new players after a match starts.
- The host can approve or kick players, lock the lobby, register appearances,
  assign teams and manage match settings. Players mark themselves ready.
- The host can pause, resume, restart or end a match and transfer hosting.
- If a non-host disconnects, pause the match until they reconnect or the
  host intervenes. If the host disconnects, end the match immediately.
- After a match, return to the same lobby and keep player registrations.

5. WEAPON AND COMBAT

- One universal weapon with fixed settings for everyone.
- Single tap fires one shot. Holding the button does not repeat fire.
- Instant hits, no recoil and no bullet spread.
- 100 HP per player. Each hit deals 25 damage to any valid hit zone.
- Four hits eliminate a full-health player. No regeneration or shields.
- 15 shots per magazine, unlimited reloads and 275 ms between shots.
- Reload manually or automatically when empty. Reload time is 2 seconds.
- Damage and firing speed stay the same at 1×, 2× and 3×.
- Friendly fire deals full damage.
- Show only the player's own health bar. Hide opponent HP and damage numbers.
- Taking damage triggers a short vibration and flashes the health bar.
- A confirmed hit briefly changes the crosshair color and plays a short sound.

6. MATCH RULES

- Support 1v1, 1v2 and 2v2. Start after a 3-second countdown.
- Eliminate the entire opposing team to win. No draws.
- No time limit, elimination quota, points or individual statistics.
- No respawns or spawn protection. Eliminated players stay out until
  the next match.
- Friendly-fire eliminations count as eliminations with no extra penalty.
- On elimination, show ELIMINATED, play a sound, give a longer vibration
  and briefly display the scoreboard.
- Show the elimination feed to everyone. Access the scoreboard through
  the pause menu.
- Do not save match history.

7. INTERFACE AND VISUAL DESIGN

7A. VISUAL IDENTITY AND MAIN MENU

- Use one fixed tactical minimalist theme with a solid black background,
  white primary elements and red accents.
- Show a brief logo animation before the main menu.
- Include only Host Game, Join Game and Settings on the main menu.
- Use slightly rounded rectangular buttons, bold condensed headings
  and clean sans-serif body text.
- Use quick fades, button feedback and subtle clicks. No background music.

7B. LOBBY AND PLAYER REGISTRATION

- Ask for a nickname after the player selects Host Game or Join Game.
- On Join Game, show the nickname and four-character room code fields
  together on one screen.
- Show Alpha and Bravo in two side-by-side columns.
- Each player card shows the nickname, team, registered color or clothing
  thumbnail, registration status and ready status.
- Keep host controls visible in the lobby. Place a dedicated team-switch
  button beside each player.
- The host taps a player card to register that player's appearance.
- Choose either patch detection or clothing detection for each player
  independently. Allow up to five samples per player.
- Use an adjustable rectangular crop. Preview the cropped image and
  extracted colors.
- Reject conflicting registrations and show a simple warning.
- Players press Ready manually. Enable Start only when every player
  is registered and ready.
- Keep registrations between matches until the room closes.

7C. IN-GAME HUD AND CONTROLS

Default landscape layout from the sketch

- Top left: Three-line menu button with the kill feed underneath.
- Top center: Detected player's name in white for both teams. Show it
  only while aiming directly at a registered patch or clothing.
- Top right: Current rounds and magazine capacity, such as 12/15,
  with the unlimited reserve symbol (∞) underneath.
- Left side: Circular flashlight button above and left of the scope button.
- Bottom left: Circular scope button with a reticle icon.
- Center: Fixed aiming crosshair.
- Below the crosshair: Horizontal reload progress bar.
- Bottom center: Yellow health bar split into four 25 HP segments,
  with a numerical health reading such as 100/100. Keep the color yellow.
- Right side: Circular reload button with a magazine icon above the
  circular fire button with a bullet icon at the bottom right.

Appearance and controls

- Use a minimal tactical HUD with thin borders and subtle transparency.
- Allow players to adjust button positions, sizes and opacity.
- Keep the crosshair centered. Use a small plus by default and allow
  alternate shapes, including a central dot and a three-line reticle and a circled dot.
- Use a white crosshair with a thin black outline. It briefly turns red
  on a confirmed hit.
- Include flashlight and settings controls. Access the scoreboard
  through the pause menu.

7D. WEAPON, SCOPES AND VISUAL EFFECTS

- Keep the weapon hidden. Firing produces sound only, with no muzzle
  flash, laser beam or projectile effect.
- Briefly change the fire button's opacity when pressed. Show a circular
  275 ms cooldown indicator on the button.
- Use one scope button to cycle instantly through 1×, 2×, 3× and back
  to 1×. Show the current magnification inside the button.
- At 2× and 3×, magnify the full camera view and keep the same
  customizable crosshair. Stay at the current zoom after firing and
  throughout reloading.
- Use only the horizontal progress bar for the reload animation.
  Turn the ammunition counter red when the magazine is empty.
- On an enemy elimination, update the kill feed and show ENEMY ELIMINATED.
- Use a simple on/off flashlight toggle.
- Allow camera brightness and contrast adjustments.
- Open in-game settings on a full screen.

8. SOUND AND HAPTICS

- Bundle freely licensed and custom AI-generated effects for offline playback.
  No music. One master volume slider. Use fixed vibration intensity.
- Only the shooter's phone plays the electronic arcade firing sound.
- Confirm hits with a sharp arcade hit marker. Follow it with a distinct
  elimination sound when the shooter eliminates an opponent.
- Damage uses only a short vibration and flashing HP bar.
- Use an arcade reload effect, mechanical empty click and subtle mechanical
  scope click. No lobby notification sounds.
- Speak “Eliminated” on self-elimination. Use the longer vibration.
- Play three countdown beeps, then a higher start beep. Announce “Victory”
  or “Defeat” for the local team.

9. PERFORMANCE AND COMPATIBILITY

- Android 10 or later. Optimize for Redmi A5 and similar budget phones.
  Offer 30 and 60 FPS where supported at 720p.
- Prioritize responsive shots and accurate hits over graphical smoothness.
  Default to 15 background analyses per second. Support adaptive rates.
- Continuously identify appearances in a region around the crosshair.
  Immediately evaluate the smaller central hit area at fire time.
- Prioritize performance over battery savings. Warn and lower workload
  automatically when hot. No monitoring interface.
- Use the APK size required. Keep memory usage at or below 1 GB.
- Use only necessary camera, networking, flashlight and vibration access.
  Select gallery images with the system picker.
- Disconnect immediately when the game is minimized. Apply Round 4 rules.
- Save personal settings locally. Session nicknames and registrations expire.

10. DEVELOPMENT AND DELIVERY

- Kotlin, native Android Views and a custom Canvas HUD. Use native C++
  and OpenCV for image processing from the first vision milestone.
- Embed a WebSocket server in the host's app.
- Run GitHub Actions on pushes to main and allow manual runs. Build a
  universal debug APK during development and optimized release at completion.
- Use distinct persistent development and release signing keys.
- Automatically download completed milestones only. Keep every download.
  Directory: Download/SimpleTag/
  Filename pattern: SimpleTag-v0.1.0.apk
- Diagnose and fix failed builds until successful or genuinely blocked.
- Test compilation, units, lint, simulated multiplayer, synthetic patch and
  clothing detection, combat, APK integrity and signing, and emulator launch.
- Use a master specification and sequential Codex prompts. Physically test
  each milestone before moving to the next. Choose model and effort by task.
- Maintain AGENTS.md, PROJECT_SPEC.md, ARCHITECTURE.md, ROADMAP.md,
  PROGRESS.md, BUGS.md, TESTING.md and README.md.
