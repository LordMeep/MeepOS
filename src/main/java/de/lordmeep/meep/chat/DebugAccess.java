package de.lordmeep.meep.chat;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

/** Zugriff auf die privaten Welt-/Chunk-Getter des F3-Overlays (per Mixin eingebaut) */
public interface DebugAccess {
    Level meep$level();

    LevelChunk meep$clientChunk();

    LevelChunk meep$serverChunk();
}
