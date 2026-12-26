package dev.ryanhcode.sable.mixinterface.compatibility.create.schematics;

import java.util.List;
import java.util.UUID;
import com.zurrtum.create.catnip.levelWrappers.SchematicLevel;
import org.joml.Quaterniond;
import org.joml.Vector3d;

public interface SchematicLevelExtension {
    public List<SchematicSubLevel> sable$getSubLevels();

    public record SchematicSubLevel(UUID uuid, Vector3d position, Quaterniond orientation, SchematicLevel level) {
    }
}

