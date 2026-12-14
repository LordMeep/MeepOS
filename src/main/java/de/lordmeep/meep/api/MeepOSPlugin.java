package de.lordmeep.meep.api;

/**
 * Einstieg für Begleit-Mods (z. B. Meepedia). In der fabric.mod.json der Begleit-Mod:
 * <pre>"entrypoints": { "meepos": ["de.example.MyPlugin"] }</pre>
 * MeepOS ruft {@link #register} einmal beim Start auf.
 */
public interface MeepOSPlugin {
    void register(MeepCompanions companions);
}
