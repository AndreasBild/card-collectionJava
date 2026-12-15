package de.maulmann.pipeline;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Package Architecture DAG Guard")
class PackageDagArchitectureTest {

    private static final Path MAIN_ROOT = Paths.get("src/main/java/de/maulmann");
    private static final Pattern IMPORT_PATTERN =
            Pattern.compile("^import\\s+(?:static\\s+)?de\\.maulmann\\.([a-z]+)\\.", Pattern.MULTILINE);

    @Test
    @DisplayName("all production classes live in cohesive subpackages forming a strict acyclic DAG")
    void productionPackagesFormStrictDag() throws Exception {
        try (Stream<Path> flatFiles = Files.list(MAIN_ROOT)) {
            List<Path> strayRootJava = flatFiles
                    .filter(p -> p.getFileName().toString().endsWith(".java"))
                    .toList();
            assertTrue(strayRootJava.isEmpty(), "No production .java files may remain directly in de.maulmann: " + strayRootJava);
        }

        Map<String, Set<String>> dependencies = new HashMap<>();
        try (Stream<Path> walk = Files.walk(MAIN_ROOT)) {
            List<Path> javaFiles = walk.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".java"))
                    .toList();

            assertTrue(javaFiles.size() >= 64, "Expected all production classes");

            for (Path file : javaFiles) {
                Path rel = MAIN_ROOT.relativize(file);
                String pkg = rel.getName(0).toString();
                dependencies.computeIfAbsent(pkg, k -> new TreeSet<>());

                String src = Files.readString(file);
                Matcher matcher = IMPORT_PATTERN.matcher(src);
                while (matcher.find()) {
                    String targetPkg = matcher.group(1);
                    if (!targetPkg.equals(pkg)) {
                        dependencies.get(pkg).add(targetPkg);
                    }
                }
            }
        }

        // Layer invariants for foundational leaf packages
        assertTrue(dependencies.get("core").isEmpty(), "core package must have zero de.maulmann dependencies: " + dependencies.get("core"));
        assertTrue(Set.of("core").containsAll(dependencies.get("model")), "model package may only depend on core: " + dependencies.get("model"));

        // Kahn's algorithm topological sort: verifies 0 cyclic dependencies
        Map<String, Integer> inDegree = new HashMap<>();
        for (String pkg : dependencies.keySet()) {
            inDegree.put(pkg, 0);
        }
        for (Map.Entry<String, Set<String>> e : dependencies.entrySet()) {
            for (String target : e.getValue()) {
                assertTrue(dependencies.containsKey(target), "Unknown target package: " + target);
                inDegree.merge(target, 1, Integer::sum);
            }
        }

        Deque<String> queue = new ArrayDeque<>();
        for (Map.Entry<String, Integer> e : inDegree.entrySet()) {
            if (e.getValue() == 0) {
                queue.add(e.getKey());
            }
        }

        List<String> topoOrder = new ArrayList<>();
        while (!queue.isEmpty()) {
            String current = queue.poll();
            topoOrder.add(current);
            for (String target : dependencies.get(current)) {
                int remaining = inDegree.get(target) - 1;
                inDegree.put(target, remaining);
                if (remaining == 0) {
                    queue.add(target);
                }
            }
        }

        Set<String> cyclic = new HashSet<>(dependencies.keySet());
        cyclic.removeAll(topoOrder);
        assertEquals(dependencies.size(), topoOrder.size(), "Cycle detected among packages: " + cyclic);
    }
}
