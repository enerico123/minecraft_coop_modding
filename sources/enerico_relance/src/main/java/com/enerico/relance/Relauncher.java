package com.enerico.relance;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.report.ReportEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

/** Ferme Minecraft et demande à Prism de relancer la même instance, sur le même serveur. */
class Relauncher {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Pattern SAFE_ADDRESS = Pattern.compile("[A-Za-z0-9._\\-:\\[\\]]+");

    /** Ce qu'il faut pour relancer, ou la clé du message qui explique pourquoi c'est impossible. */
    record Plan(Path prism, String instance, Path dataDir, String server, String problem) {
        boolean possible() {
            return problem == null;
        }

        private static Plan impossible(String key) {
            return new Plan(null, null, null, null, "enerico_relance.problem." + key);
        }
    }

    static Plan plan() {
        if (!System.getProperty("os.name", "").startsWith("Windows")) return Plan.impossible("system");

        // Prism transmet ces variables au jeu qu'il lance.
        String instance = System.getenv("INST_ID");
        String instanceDir = System.getenv("INST_DIR");
        if (instance == null || instance.isBlank() || instance.contains("\"")) return Plan.impossible("not_prism");

        Path prism = findPrism();
        if (prism == null) return Plan.impossible("prism_missing");

        return new Plan(prism, instance, customDataDir(prism, instanceDir), lastServer(), null);
    }

    /** Dernier serveur auquel le jeu a tenté de se connecter (même si la connexion a été refusée). */
    static String lastServer() {
        var server = Minecraft.getInstance().getReportingContext().environment.server();
        if (server instanceof ReportEnvironment.Server.ThirdParty thirdParty
                && SAFE_ADDRESS.matcher(thirdParty.ip()).matches()) {
            return thirdParty.ip();
        }
        return null;
    }

    private static Path findPrism() {
        String forced = Config.PRISM_PATH.get().trim();
        if (!forced.isEmpty()) return existing(Path.of(forced));

        // Le plus fiable : Prism est le programme qui a lancé le jeu.
        Optional<ProcessHandle> parent = ProcessHandle.current().parent();
        for (int depth = 0; depth < 4 && parent.isPresent(); depth++) {
            Optional<String> command = parent.get().info().command();
            if (command.isPresent() && command.get().toLowerCase().endsWith("prismlauncher.exe")) {
                return Path.of(command.get());
            }
            parent = parent.get().parent();
        }

        // Sinon, les emplacements d'installation habituels.
        List<Path> candidates = new ArrayList<>();
        addIfSet(candidates, "LOCALAPPDATA", "Programs/PrismLauncher/prismlauncher.exe");
        addIfSet(candidates, "ProgramFiles", "PrismLauncher/prismlauncher.exe");
        addIfSet(candidates, "USERPROFILE", "scoop/apps/prismlauncher/current/prismlauncher.exe");
        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate)) return candidate;
        }
        return null;
    }

    private static void addIfSet(List<Path> paths, String variable, String rest) {
        String base = System.getenv(variable);
        if (base != null) paths.add(Path.of(base).resolve(rest));
    }

    private static Path existing(Path path) {
        return Files.isRegularFile(path) ? path : null;
    }

    /** Si Prism range ses instances ailleurs que d'habitude, il faudra le lui redire au lancement. */
    private static Path customDataDir(Path prism, String instanceDir) {
        if (instanceDir == null) return null;
        Path instances = Path.of(instanceDir).getParent();
        Path data = instances == null ? null : instances.getParent();
        if (data == null || !Files.isRegularFile(data.resolve("prismlauncher.cfg"))) return null;
        String appData = System.getenv("APPDATA");
        if (appData != null && data.equals(Path.of(appData, "PrismLauncher"))) return null;
        return data.equals(prism.getParent()) ? null : data;
    }

    /** Lance le petit script qui attend la fermeture du jeu, puis ferme le jeu. */
    static boolean relaunch(Plan plan) {
        try {
            Path folder = Files.createDirectories(FMLPaths.GAMEDIR.get().resolve("config").resolve("enerico_relance"));
            Path script = folder.resolve("relance.ps1");
            try (InputStream in = Relauncher.class.getResourceAsStream("/enerico_relance/relance.ps1")) {
                Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
            }

            List<String> command = new ArrayList<>(List.of(
                    "powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden",
                    "-File", script.toString(), "-Detach",
                    "-GamePid", Long.toString(ProcessHandle.current().pid()),
                    "-Prism", plan.prism().toString(),
                    "-Instance", plan.instance()));
            if (plan.server() != null) command.addAll(List.of("-Server", plan.server()));
            if (plan.dataDir() != null) command.addAll(List.of("-DataDir", plan.dataDir().toString()));

            new ProcessBuilder(command)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            LOGGER.info("Relance demandée : instance '{}', serveur {}", plan.instance(), plan.server());
            Files.writeString(folder.resolve(Retry.MARKER_FILE),
                    String.valueOf(plan.server()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.error("Impossible de préparer la relance", e);
            return false;
        }
        Minecraft.getInstance().stop();
        return true;
    }
}
