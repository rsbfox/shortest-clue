# Testing Shortest Clue

## Automated tests

No game needed:

```
./gradlew test
```

Most tests check one piece of logic against RuneLite's own clue data (key steps, kill places, items needed,
STASH units, settings). A few are worth knowing about:

- `HotColdSimulationTest` plays every master and every beginner hot/cold clue to the end, once with each spot
  as the answer, using the same planner the plugin uses. The readings come from the answer's distance and
  RuneLite's own hot/cold solver narrows the spots. It prints a summary line per clue type (spots, unsolved,
  readings and rough ticks per clue). Run it with `./gradlew test --tests '*HotColdSimulation*' -i`
  to see the numbers; use it to compare a change to `HotColdPlanner` before and after.
- `PluginInjectionTest` checks the plugin injects no other plugin (since RuneLite 1.13.1 that stops it loading).

## Running the plugin in a development client

`src/test/java/com/shortestclue/ShortestCluePluginTest.java` has a `main` method that starts RuneLite with
Shortest Clue built in. In IntelliJ:

1. Open the project (it is a normal Gradle project).
2. Run `ShortestCluePluginTest.main` with the VM option `-ea` and the program argument `--developer-mode`.
3. In that client, install **Shortest Path** from the Plugin Hub if it isn't already: Shortest Clue only
   computes targets and asks Shortest Path to draw the path.
