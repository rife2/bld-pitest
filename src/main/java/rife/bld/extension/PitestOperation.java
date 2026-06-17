/*
 * Copyright 2023-2026 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package rife.bld.extension;

import edu.umd.cs.findbugs.annotations.NonNull;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import rife.bld.BaseProject;
import rife.bld.extension.tools.ClasspathTools;
import rife.bld.extension.tools.CollectionTools;
import rife.bld.extension.tools.ObjectTools;
import rife.bld.extension.tools.TextTools;
import rife.bld.operations.AbstractProcessOperation;
import rife.bld.operations.exceptions.ExitStatusException;
import rife.tools.exceptions.FileUtilsErrorException;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Mutation testing and coverage with <a href="https://pitest.org">PIT</a>.
 *
 * @author <a href="https://erik.thauvin.net/">Erik C. Thauvin</a>
 * @since 1.0
 */
@SuppressFBWarnings(
        value = "EI_EXPOSE_REP",
        justification = "Builder pattern intentionally exposes mutable collections; callers may add to them directly"
)
public class PitestOperation extends AbstractProcessOperation<PitestOperation> {

    private static final String FALSE = Boolean.FALSE.toString();
    private static final String SOURCE_DIRS = "--sourceDirs";
    private static final String TRUE = Boolean.TRUE.toString();
    private static final Logger logger = Logger.getLogger(PitestOperation.class.getName());
    private final Map<String, String> options_ = new LinkedHashMap<>();
    private final Set<String> pluginConfig_ = new LinkedHashSet<>();
    private BaseProject project_;

    /**
     * Performs the operation.
     *
     * @throws InterruptedException    when the operation was interrupted
     * @throws IOException             when an exception occurred during the execution of the process
     * @throws FileUtilsErrorException when an exception occurred during the retrieval of the operation output
     * @throws ExitStatusException     when the exit status was changed during the operation
     */
    @Override
    public void execute() throws IOException, FileUtilsErrorException, InterruptedException, ExitStatusException {
        if (!silent() && logger.isLoggable(Level.INFO)) {
            logger.info("Performing PIT mutation testing...");
        }
        super.execute();
    }

    /**
     * Part of the {@link #execute} operation, constructs the command list
     * to use for building the process.
     */
    @Override
    protected List<String> executeConstructProcessCommandList() {
        Objects.requireNonNull(project_, "A project must be specified.");

        final List<String> args = new ArrayList<>();

        args.add(javaTool());
        args.add("-cp");
        args.add(buildClasspath());
        args.add("org.pitest.mutationtest.commandline.MutationCoverageReport");

        options_.putIfAbsent(SOURCE_DIRS, project_.srcDirectory().getPath());

        options_.forEach((k, v) -> {
            args.add(k);
            if (!v.isEmpty()) {
                args.add(v);
            }
        });

        for (var kv : pluginConfig_) {
            Collections.addAll(args, "--pluginConfiguration", kv);
        }


        if (!silent() && logger.isLoggable(Level.FINE)) {
            logger.fine(String.join(" ", args));
        }

        return args;
    }

    /**
     * Configures the operation from a {@link BaseProject}.
     * <p>
     * The {@link #sourceDirs(File...) source directories} will set the project's source directories
     * during execution, if not already set.
     *
     * @param project the project to configure the operation from
     * @return this operation instance
     * @throws NullPointerException if {@code project} is null
     */
    @Override
    public PitestOperation fromProject(@NonNull BaseProject project) {
        project_ = Objects.requireNonNull(project, "The project must not be null");
        return this;
    }

    /**
     * Line arguments for child JVMs.
     *
     * @param line the line arguments
     * @return this operation instance
     * @throws NullPointerException     if {@code line} is null
     * @throws IllegalArgumentException if {@code line} is blank
     */
    public PitestOperation argLine(@NonNull String line) {
        return opt("--argLine", line);
    }

    /**
     * List of packages and classes which are to be considered outside the scope of mutation. Any lines of code
     * containing calls to these classes will not be mutated.
     * <p>
     * If a list is not explicitly supplied then PIT will default to a list of common logging packages as follows
     * <p>
     * <ul>
     * <li>java.util.logging</li>
     * <li>org.apache.log4j</li>
     * <li>org.slf4j</li>
     * <li>org.apache.commons.logging</li>
     * </ul>
     * <p>
     * If the feature {@code FLOGCALL} is disabled, this parameter is ignored and logging calls are also mutated.
     *
     * @param values the list of packages
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains blank elements
     * @see #avoidCallsTo(String...)
     */
    public PitestOperation avoidCallsTo(@NonNull Collection<String> values) {
        return optJoin("--avoidCallsTo", values);
    }

    /**
     * List of packages and classes which are to be considered outside the scope of mutation. Any lines of code
     * containing calls to these classes will not be mutated.
     * <p>
     * If a list is not explicitly supplied then PIT will default to a list of common logging packages as follows
     * <p>
     * <ul>
     * <li>java.util.logging</li>
     * <li>org.apache.log4j</li>
     * <li>org.slf4j</li>
     * <li>org.apache.commons.logging</li>
     * </ul>
     * <p>
     * If the feature {@code FLOGCALL} is disabled, this parameter is ignored and logging calls are also mutated.
     *
     * @param values the list of packages
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains empty elements
     * @see #avoidCallsTo(Collection)
     */
    public PitestOperation avoidCallsTo(@NonNull String... values) {
        ObjectTools.requireNotEmpty(values, "avoidCallsTo");
        return avoidCallsTo(List.of(values));
    }

    /**
     * List of additional classpath entries to use when looking for tests and mutable code.
     * <p>
     * These will be used in addition to the classpath with which PIT is launched.
     *
     * @param values the list of paths
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains blank elements
     * @see #classPath(String...)
     */
    public PitestOperation classPath(@NonNull Collection<String> values) {
        return optJoin("--classPath", values);
    }

    /**
     * List of additional classpath entries to use when looking for tests and mutable code.
     * <p>
     * These will be used in addition to the classpath with which PIT is launched.
     *
     * @param values one or more paths
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains empty elements
     * @see #classPath(Collection)
     */
    public PitestOperation classPath(@NonNull String... values) {
        ObjectTools.requireNotEmpty(values, "classPath");
        return classPath(List.of(values));
    }

    /**
     * List of additional classpath entries to use when looking for tests and mutable code.
     * <p>
     * These will be used in addition to the classpath with which PIT is launched.
     *
     * @param values one or more paths
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is null
     * @throws IllegalArgumentException if {@code values} is empty
     * @see #classPathFiles(Collection)
     */
    public PitestOperation classPath(@NonNull File... values) {
        ObjectTools.requireNotEmpty(values, "classPath");
        return classPathFiles(List.of(values));
    }

    /**
     * List of additional classpath entries to use when looking for tests and mutable code.
     * <p>
     * These will be used in addition to the classpath with which PIT is launched.
     *
     * @param values one or more paths
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is null
     * @throws IllegalArgumentException if {@code values} is empty
     * @see #classPathPaths(Collection)
     */
    public PitestOperation classPath(@NonNull Path... values) {
        ObjectTools.requireNotEmpty(values, "classPath");
        return classPathPaths(List.of(values));
    }

    /**
     * File with a list of additional classpath elements (one per line).
     *
     * @param file the file
     * @return this operation instance
     * @throws NullPointerException     if {@code file} is null
     * @throws IllegalArgumentException if {@code file} is blank
     * @see #classPathFile(Path)
     * @see #classPathFile(File)
     */
    public PitestOperation classPathFile(@NonNull String file) {
        return opt("--classPathFile", file);
    }

    /**
     * File with a list of additional classpath elements (one per line).
     *
     * @param file the file
     * @return this operation instance
     * @throws NullPointerException if {@code file} is null
     * @see #classPathFile(Path)
     * @see #classPathFile(File)
     */
    public PitestOperation classPathFile(@NonNull File file) {
        ObjectTools.requireNonNull(file, "classPathFile");
        return classPathFile(file.getAbsolutePath());
    }

    /**
     * File with a list of additional classpath elements (one per line).
     *
     * @param path the file
     * @return this operation instance
     * @throws NullPointerException if {@code path} is null
     * @see #classPathFile(String)
     * @see #classPathFile(File)
     */
    public PitestOperation classPathFile(@NonNull Path path) {
        ObjectTools.requireNonNull(path, "classPathFile");
        return classPathFile(path.toAbsolutePath().toString());
    }

    /**
     * Additional classpath entries to use when looking for tests and mutable code.
     *
     * @param values the list of paths
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is null
     * @throws IllegalArgumentException if {@code values} is empty
     * @see #classPath(File...)
     */
    public PitestOperation classPathFiles(@NonNull Collection<File> values) {
        return optFiles("--classPath", values);
    }

    /**
     * Additional classpath entries to use when looking for tests and mutable code.
     *
     * @param values the list of paths
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is null
     * @throws IllegalArgumentException if {@code values} is empty
     * @see #classPath(Path...)
     */
    public PitestOperation classPathPaths(@NonNull Collection<Path> values) {
        return optFiles("--classPath", CollectionTools.combinePathsToFiles(values));
    }

    /**
     * Directory to examine for configuration.
     *
     * @param dir the directory
     * @return this operation instance
     * @throws NullPointerException if {@code dir} is null
     * @see #configDir(String)
     * @see #configDir(Path)
     */
    public PitestOperation configDir(@NonNull File dir) {
        ObjectTools.requireNonNull(dir, "configDir");
        return configDir(dir.getAbsolutePath());
    }

    /**
     * Directory to examine for configuration.
     *
     * @param dir the directory path
     * @return this operation instance
     * @throws NullPointerException if {@code dir} is null
     * @see #configDir(File)
     * @see #configDir(String)
     */
    public PitestOperation configDir(@NonNull Path dir) {
        ObjectTools.requireNonNull(dir, "configDir");
        return configDir(dir.toFile());
    }

    /**
     * Directory to examine for configuration.
     *
     * @param dir the directory
     * @return this operation instance
     * @throws NullPointerException     if {@code dir} is null
     * @throws IllegalArgumentException if {@code dir} is blank
     * @see #configDir(Path)
     * @see #configDir(File)
     */
    public PitestOperation configDir(@NonNull String dir) {
        return opt("--configDir", dir);
    }

    /**
     * Line coverage threshold below which the build will fail. This is an integer percent (0-100) that represents the
     * fraction of the project covered by the tests.
     *
     * @param threshold the threshold
     * @return this operation instance
     */
    public PitestOperation coverageThreshold(int threshold) {
        validateThreshold("Coverage", threshold);
        options_.put("--coverageThreshold", String.valueOf(threshold));
        return this;
    }

    /**
     * Flag to indicate if PIT should attempt to detect the inlined code generated by the java compiler in order to
     * implement {@code finally} blocks. Each copy of the inlined code would normally be mutated separately, resulting
     * in multiple identical looking mutations. When inlined code detection is enabled PIT will attempt to spot inlined
     * code and create only a single mutation that mutates all affected instructions simultaneously.
     * <p>
     * The algorithm cannot easily distinguish between inlined copies of code, and genuine duplicate instructions on
     * the same line within a {@code finally} block.
     * <p>
     * In the case of any doubt PIT will act cautiously and assume that the code is not inlined.
     * <p>
     * This will be detected as two separate inlined instructions
     * <pre>
     * finally {
     *   int++;
     *   int++;
     * }
     * </pre>
     * But this will look confusing so PIT will assume no in-lining is taking place.
     * <pre>
     * finally {
     * &nbsp;&nbsp;int++; int++;
     * }
     * </pre>
     * This sort of pattern might not be common with integer addition, but things like string concatenation are likely
     * to produce multiple similar instructions on the same line.
     * <p>
     * Defaults to {@code true}
     *
     * @param value {@code true} or {@code false}
     * @return this operation instance
     */
    public PitestOperation detectInlinedCode(boolean value) {
        return optBool("--detectInlinedCode", value);
    }

    /**
     * Whether to run in dry run mode.
     * <p>
     * Defaults to {@code false}
     *
     * @param value {@code true} or {@code false}
     * @return this operation instance
     */
    public PitestOperation dryRun(boolean value) {
        return optBool("--dryRun", value);
    }

    /**
     * List of globs to match against class names. Matching classes will be excluded from mutation.
     *
     * @param values the excluded classes
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains blank elements
     * @see #excludedClasses(String...)
     */
    public PitestOperation excludedClasses(@NonNull Collection<String> values) {
        return optJoin("--excludedClasses", values);
    }

    /**
     * List of globs to match against class names. Matching classes will be excluded from mutation.
     *
     * @param values the excluded classes
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains empty elements
     * @see #excludedClasses(Collection)
     */
    public PitestOperation excludedClasses(@NonNull String... values) {
        ObjectTools.requireNotEmpty(values, "excludedClasses");
        return excludedClasses(List.of(values));
    }

    /**
     * List of TestNG groups/JUnit categories to exclude from mutation analysis
     * <p>
     * Note that only class level categories are supported.
     *
     * @param values the excluded groups
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains blank elements
     * @see #excludedGroups(String...)
     */
    public PitestOperation excludedGroups(@NonNull Collection<String> values) {
        return optJoin("--excludedGroups", values);
    }

    /**
     * List of TestNG groups/JUnit categories to exclude from mutation analysis
     * <p>
     * Note that only class level categories are supported.
     *
     * @param values one or more excluded groups
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains empty elements
     * @see #excludedGroups(Collection)
     */
    public PitestOperation excludedGroups(@NonNull String... values) {
        ObjectTools.requireNotEmpty(values, "excludedGroups");
        return excludedGroups(List.of(values));
    }

    /**
     * List of globs to match against method names. Methods matching the globs will be excluded from mutation.
     *
     * @param values the excluded methods
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains blank elements
     * @see #excludedMethods(String...)
     */
    public PitestOperation excludedMethods(@NonNull Collection<String> values) {
        return optJoin("--excludedMethods", values);
    }

    /**
     * List of globs to match against method names. Methods matching the globs will be excluded from mutation.
     *
     * @param values one or more excluded methods
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains empty elements
     * @see #excludedMethods(Collection)
     */
    public PitestOperation excludedMethods(@NonNull String... values) {
        ObjectTools.requireNotEmpty(values, "excludedMethods");
        return excludedMethods(List.of(values));
    }

    /**
     * JUnit4 runners to exclude.
     *
     * @param runners the runners
     * @return this operation instance
     * @throws NullPointerException     if {@code runners} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code runners} is empty or contains empty elements
     */
    public PitestOperation excludedRunners(@NonNull String... runners) {
        ObjectTools.requireNotEmpty(runners, "excludedRunners");
        return excludedRunners(List.of(runners));
    }

    /**
     * JUnit4 runners to exclude.
     *
     * @param runners the runners
     * @return this operation instance
     * @throws NullPointerException     if {@code runners} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code runners} is empty or contains blank elements
     */
    public PitestOperation excludedRunners(@NonNull Collection<String> runners) {
        return optJoin("--excludedRunners", runners);
    }

    /**
     * List of globs to match against test class names. Matching tests will not be run (note if a test suite includes
     * an excluded class, then it will "leak" back in).
     *
     * @param values the excluded tests
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains blank elements
     * @see #excludedTestClasses(String...)
     */
    public PitestOperation excludedTestClasses(@NonNull Collection<String> values) {
        return optJoin("--excludedTestClasses", values);
    }

    /**
     * List of globs to match against test class names. Matching tests will not be run (note if a test suite includes
     * an excluded class, then it will "leak" back in).
     *
     * @param values one or more excluded tests
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains empty elements
     * @see #excludedTestClasses(Collection)
     */
    public PitestOperation excludedTestClasses(@NonNull String... values) {
        ObjectTools.requireNotEmpty(values, "excludedTestClasses");
        return excludedTestClasses(List.of(values));
    }

    /**
     * Whether or not to dump per test line coverage data to disk.
     * <p>
     * Defaults to {@code false}
     *
     * @param value {@code true} or {@code false}
     * @return this operation instance
     */
    public PitestOperation exportLineCoverage(boolean value) {
        return optBool("--exportLineCoverage", value);
    }

    /**
     * Whether to throw error if no mutations found.
     * <p>
     * Defaults to {@code true}
     *
     * @param value {@code true} or {@code false}
     * @return this operation instance
     */
    public PitestOperation failWhenNoMutations(boolean value) {
        return optBool("--failWhenNoMutations", value);
    }

    /**
     * List of features to enable/disable
     *
     * @param values one or more features
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains blank elements
     * @see #features(String...)
     */
    public PitestOperation features(@NonNull Collection<String> values) {
        return optJoin("--features", values);
    }

    /**
     * List of features to enable/disable
     *
     * @param values one or more features
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains empty elements
     * @see #features(Collection)
     */
    public PitestOperation features(@NonNull String... values) {
        ObjectTools.requireNotEmpty(values, "features");
        return features(List.of(values));
    }

    /**
     * Whether to create a full mutation matrix
     *
     * @param value {@code true} or {@code false}
     * @return this operation instance
     */
    public PitestOperation fullMutationMatrix(boolean value) {
        return optBool("--fullMutationMatrix", value);
    }

    /**
     * Path to a file containing history information for incremental analysis.
     *
     * @param path the path
     * @return this operation instance
     * @throws NullPointerException     if {@code path} is null
     * @throws IllegalArgumentException if {@code path} is blank
     * @see #historyInputLocation(File)
     * @see #historyInputLocation(Path)
     */
    public PitestOperation historyInputLocation(@NonNull String path) {
        return opt("--historyInputLocation", path);
    }

    /**
     * Path to a file containing history information for incremental analysis.
     *
     * @param path the path
     * @return this operation instance
     * @throws NullPointerException if {@code path} is null
     * @see #historyInputLocation(String)
     * @see #historyInputLocation(Path)
     */
    public PitestOperation historyInputLocation(@NonNull File path) {
        ObjectTools.requireNonNull(path, "historyInputLocation");
        return historyInputLocation(path.getAbsolutePath());
    }

    /**
     * Path to a file containing history information for incremental analysis.
     *
     * @param path the path
     * @return this operation instance
     * @throws NullPointerException if {@code path} is null
     * @see #historyInputLocation(String)
     * @see #historyInputLocation(File)
     */
    public PitestOperation historyInputLocation(@NonNull Path path) {
        ObjectTools.requireNonNull(path, "historyInputLocation");
        return historyInputLocation(path.toFile());
    }

    /**
     * Path to write history information for incremental analysis. May be the same as
     * {@link #historyInputLocation(String)}.
     *
     * @param path the path
     * @return this operation instance
     * @throws NullPointerException     if {@code path} is null
     * @throws IllegalArgumentException if {@code path} is blank
     * @see #historyOutputLocation(File)
     * @see #historyOutputLocation(Path)
     */
    public PitestOperation historyOutputLocation(@NonNull String path) {
        return opt("--historyOutputLocation", path);
    }

    /**
     * Path to write history information for incremental analysis. May be the same as
     * {@link #historyInputLocation(String)}.
     *
     * @param path the path
     * @return this operation instance
     * @throws NullPointerException if {@code path} is null
     * @see #historyOutputLocation(String)
     * @see #historyOutputLocation(Path)
     */
    public PitestOperation historyOutputLocation(@NonNull File path) {
        ObjectTools.requireNonNull(path, "historyOutputLocation");
        return historyOutputLocation(path.getAbsolutePath());
    }

    /**
     * Path to write history information for incremental analysis. May be the same as
     * {@link #historyInputLocation(String)}.
     *
     * @param path the path
     * @return this operation instance
     * @throws NullPointerException if {@code path} is null
     * @see #historyOutputLocation(String)
     * @see #historyOutputLocation(File)
     */
    public PitestOperation historyOutputLocation(@NonNull Path path) {
        ObjectTools.requireNonNull(path, "historyOutputLocation");
        return historyOutputLocation(path.toFile());
    }

    /**
     * Indicates if the PIT should try to mutate classes on the classpath with which it was launched. If not supplied
     * this flag defaults to {@code true}. If set to {@code false} only classes found on the paths specified by the
     * {@link #classPath(String...)  classPath}
     * <p>
     * Defaults to {@code true}
     *
     * @param value {@code true} or {@code false}
     * @return this operation instance
     */
    public PitestOperation includeLaunchClasspath(boolean value) {
        return optBool("--includeLaunchClasspath", value);
    }

    /**
     * List of TestNG groups/JUnit categories to include in mutation analysis. Note that only class level categories are
     * supported.
     *
     * @param values the list of included groups
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains blank elements
     * @see #includedGroups(String...)
     */
    public PitestOperation includedGroups(@NonNull Collection<String> values) {
        return optJoin("--includedGroups", values);
    }

    /**
     * List of TestNG groups/JUnit categories to include in mutation analysis. Note that only class level categories
     * are supported.
     *
     * @param values one or more included groups
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains empty elements
     */
    public PitestOperation includedGroups(@NonNull String... values) {
        ObjectTools.requireNotEmpty(values, "includedGroups");
        return includedGroups(List.of(values));
    }

    /**
     * Test methods that should be included for challenging the mutants.
     *
     * @param testMethod the test methods
     * @return this operation instance
     * @throws NullPointerException     if {@code testMethod} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code testMethod} is empty or contains empty elements
     */
    public PitestOperation includedTestMethods(@NonNull String... testMethod) {
        ObjectTools.requireNotEmpty(testMethod, "includedTestMethods");
        return includedTestMethods(List.of(testMethod));
    }

    /**
     * Test methods that should be included for challenging the mutants.
     *
     * @param testMethod the test methods
     * @return this operation instance
     * @throws NullPointerException     if {@code testMethod} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code testMethod} is empty or contains blank elements
     */
    public PitestOperation includedTestMethods(@NonNull Collection<String> testMethod) {
        return optJoin("--includedTestMethods", testMethod);
    }

    /**
     * Input encoding.
     * <p>
     * Default is {@code UTF-8}.
     *
     * @param encoding the encoding
     * @return this operation instance
     * @throws NullPointerException     if {@code encoding} is null
     * @throws IllegalArgumentException if {@code encoding} is blank
     */
    public PitestOperation inputEncoding(@NonNull String encoding) {
        return opt("--inputEncoding", encoding);
    }

    /**
     * Argument string to use when PIT launches child processes. This is most commonly used to increase the amount of
     * memory available to the process, but may be used to pass any valid JVM argument.
     *
     * @param args the list of args
     * @return this operation instance
     * @throws NullPointerException     if {@code args} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code args} is empty or contains blank elements
     * @see #jvmArgs(String...)
     */
    public PitestOperation jvmArgs(@NonNull Collection<String> args) {
        return optJoin("--jvmArgs", args);
    }

    /**
     * Argument string to use when PIT launches child processes. This is most commonly used to increase the amount of
     * memory available to the process, but may be used to pass any valid JVM argument.
     *
     * @param args one or more args
     * @return this operation instance
     * @throws NullPointerException     if {@code args} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code args} is empty or contains empty elements
     * @see #jvmArgs(Collection)
     */
    public PitestOperation jvmArgs(@NonNull String... args) {
        ObjectTools.requireNotEmpty(args, "jvmArgs");
        return jvmArgs(List.of(args));
    }

    /**
     * The path to the java executable to be used to launch test with. If none is supplied defaults to the one
     * pointed to by {@code JAVA_HOME}.
     *
     * @param path the path
     * @return this operation instance
     * @throws NullPointerException     if {@code path} is null
     * @throws IllegalArgumentException if {@code path} is blank
     * @see #jvmPath(File)
     * @see #jvmPath(Path)
     */
    public PitestOperation jvmPath(@NonNull String path) {
        return opt("--jvmPath", path);
    }

    /**
     * The path to the java executable to be used to launch test with. If none is supplied defaults to the one
     * pointed to by {@code JAVA_HOME}.
     *
     * @param path the path
     * @return this operation instance
     * @throws NullPointerException if {@code path} is null
     * @see #jvmPath(Path)
     * @see #jvmPath(String)
     */
    public PitestOperation jvmPath(@NonNull File path) {
        ObjectTools.requireNonNull(path, "jvmPath");
        return jvmPath(path.getAbsolutePath());
    }

    /**
     * The path to the java executable to be used to launch test with. If none is supplied defaults to the one
     * pointed to by {@code JAVA_HOME}.
     *
     * @param path the path
     * @return this operation instance
     * @throws NullPointerException if {@code path} is null
     * @see #jvmPath(File)
     * @see #jvmPath(String)
     */
    public PitestOperation jvmPath(@NonNull Path path) {
        ObjectTools.requireNonNull(path, "jvmPath");
        return jvmPath(path.toFile());
    }

    /**
     * Maximum number of surviving mutants to allow without throwing an error.
     *
     * @param max the max number
     * @return this operation instance
     */
    public PitestOperation maxMutationsPerClass(int max) {
        options_.put("--maxMutationsPerClass", String.valueOf(max));
        return this;
    }

    /**
     * Maximum number of surviving mutants to allow without throwing an error.
     *
     * @param max the maximum number
     * @return this operation instance
     */
    public PitestOperation maxSurviving(int max) {
        options_.put("--maxSurviving", String.valueOf(max));
        return this;
    }

    /**
     * List of classpaths which should be considered to contain mutable code. If your build maintains separate output
     * directories for tests and production classes this parameter should be set to your code output directory in order
     * to avoid mutating test helper classes etc.
     * <p>
     * If no mutableCodePath is supplied PIT will default to considering anything not defined within a jar or zip file
     * as being a candidate for mutation.
     * <p>
     * PIT will always attempt not to mutate test classes even if they are defined on a mutable path.
     *
     * @param values the list of values
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains blank elements
     * @see #mutableCodePaths(String...)
     */
    public PitestOperation mutableCodePaths(@NonNull Collection<String> values) {
        return optJoin("--mutableCodePaths", values);
    }

    /**
     * List of classpaths which should be considered to contain mutable code. If your build maintains separate output
     * directories for tests and production classes this parameter should be set to your code output directory in order
     * to avoid mutating test helper classes etc.
     * <p>
     * If no mutableCodePath is supplied PIT will default to considering anything not defined within a jar or zip file
     * as being a candidate for mutation.
     * <p>
     * PIT will always attempt not to mutate test classes even if they are defined on a mutable path.
     *
     * @param values one or more values
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains empty elements
     * @see #mutableCodePaths(Collection)
     */
    public PitestOperation mutableCodePaths(@NonNull String... values) {
        ObjectTools.requireNotEmpty(values, "mutableCodePaths");
        return mutableCodePaths(List.of(values));
    }

    /**
     * List of classpaths which should be considered to contain mutable code. If your build maintains separate output
     * directories for tests and production classes this parameter should be set to your code output directory in order
     * to avoid mutating test helper classes etc.
     * <p>
     * If no mutableCodePath is supplied PIT will default to considering anything not defined within a jar or zip file
     * as being a candidate for mutation.
     * <p>
     * PIT will always attempt not to mutate test classes even if they are defined on a mutable path.
     *
     * @param values one or more values
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains empty elements
     * @see #mutableCodePathsFiles(Collection)
     */
    public PitestOperation mutableCodePaths(@NonNull File... values) {
        ObjectTools.requireNotEmpty(values, "mutableCodePaths");
        return mutableCodePathsFiles(List.of(values));
    }

    /**
     * List of classpaths which should be considered to contain mutable code. If your build maintains separate output
     * directories for tests and production classes this parameter should be set to your code output directory in order
     * to avoid mutating test helper classes etc.
     * <p>
     * If no mutableCodePath is supplied PIT will default to considering anything not defined within a jar or zip file
     * as being a candidate for mutation.
     * <p>
     * PIT will always attempt not to mutate test classes even if they are defined on a mutable path.
     *
     * @param values one or more values
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is null
     * @throws IllegalArgumentException if {@code values} is empty
     * @see #mutableCodePathsPaths(Collection)
     */
    public PitestOperation mutableCodePaths(@NonNull Path... values) {
        ObjectTools.requireNotEmpty(values, "mutableCodePaths");
        return mutableCodePathsPaths(List.of(values));
    }

    /**
     * List of classpaths which should be considered to contain mutable code. If your build maintains separate output
     * directories for tests and production classes this parameter should be set to your code output directory in order
     * to avoid mutating test helper classes etc.
     * <p>
     * If no mutableCodePath is supplied PIT will default to considering anything not defined within a jar or zip file
     * as being a candidate for mutation.
     * <p>
     * PIT will always attempt not to mutate test classes even if they are defined on a mutable path.
     *
     * @param values the list of values
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is null
     * @throws IllegalArgumentException if {@code values} is empty
     * @see #mutableCodePaths(File...)
     */
    public PitestOperation mutableCodePathsFiles(@NonNull Collection<File> values) {
        return optFiles("--mutableCodePaths", values);
    }

    /**
     * List of classpaths which should be considered to contain mutable code. If your build maintains separate output
     * directories for tests and production classes this parameter should be set to your code output directory in order
     * to avoid mutating test helper classes etc.
     * <p>
     * If no mutableCodePath is supplied PIT will default to considering anything not defined within a jar or zip file
     * as being a candidate for mutation.
     * <p>
     * PIT will always attempt not to mutate test classes even if they are defined on a mutable path.
     *
     * @param values the list of values
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is null
     * @throws IllegalArgumentException if {@code values} is empty
     * @see #mutableCodePaths(Path...)
     */
    public PitestOperation mutableCodePathsPaths(@NonNull Collection<Path> values) {
        return optFiles("--mutableCodePaths", CollectionTools.combinePathsToFiles(values));
    }

    /**
     * Mutation engine to use.
     * <p>
     * Defaults to {@code gregor}
     *
     * @param engine the engine
     * @return this operation instance
     * @throws NullPointerException     if {@code engine} is null
     * @throws IllegalArgumentException if {@code engine} is blank
     */
    public PitestOperation mutationEngine(@NonNull String engine) {
        return opt("--mutationEngine", engine);
    }

    /**
     * Mutation score threshold below which the build will fail. This is an integer percent (0-100) that represents the
     * fraction of killed mutations out of all mutations.
     * <p>
     * Please bear in mind that your build may contain equivalent mutations. Careful thought must therefore be given
     * when selecting a threshold.
     *
     * @param threshold the threshold
     * @return this operation instance
     */
    public PitestOperation mutationThreshold(int threshold) {
        validateThreshold("Mutation", threshold);
        options_.put("--mutationThreshold", String.valueOf(threshold));
        return this;
    }

    /**
     * Maximum number of mutations to include.
     *
     * @param size the size
     * @return this operation instance
     */
    public PitestOperation mutationUnitSize(int size) {
        options_.put("--mutationUnitSize", String.valueOf(size));
        return this;
    }

    /**
     * List of mutation operators.
     *
     * @param values one or more mutators
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains blank elements
     * @see #mutators(String...)
     */
    public PitestOperation mutators(@NonNull Collection<String> values) {
        return optJoin("--mutators", values);
    }

    /**
     * List of mutation operators.
     *
     * @param values the list of mutators
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains empty elements
     * @see #mutators(Collection)
     */
    public PitestOperation mutators(@NonNull String... values) {
        ObjectTools.requireNotEmpty(values, "mutators");
        return mutators(List.of(values));
    }

    /**
     * Returns the PIT options.
     *
     * @return the mutable map of options
     */
    public Map<String, String> options() {
        return options_;
    }

    /**
     * Output encoding.
     * <p>
     * Default is {@code UTF-8}.
     *
     * @param encoding the encoding
     * @return this operation instance
     * @throws NullPointerException     if {@code encoding} is null
     * @throws IllegalArgumentException if {@code encoding} is blank
     */
    public PitestOperation outputEncoding(@NonNull String encoding) {
        return opt("--outputEncoding", encoding);
    }

    /**
     * A list of formats in which to write mutation results as the mutations are analysed.
     * <p>
     * Supported formats are {@link OutputFormat#HTML}, {@link OutputFormat#XML}, {@link OutputFormat#CSV}.
     * <p>
     * Defaults to {@link OutputFormat#HTML}.
     *
     * @param formats one or more output formats
     * @return this operation instance
     * @throws NullPointerException     if {@code formats} is null
     * @throws IllegalArgumentException if {@code formats} is empty, or contains {@code null} elements
     */
    public PitestOperation outputFormats(@NonNull OutputFormat... formats) {
        ObjectTools.requireNotEmpty(formats, "outputFormats");
        options_.put("--outputFormats",
                Arrays.stream(formats).map(Enum::name).distinct().collect(Collectors.joining(",")));
        return this;
    }

    /**
     * Custom plugin properties.
     * <p>
     * Duplicates are ignored, insertion order is preserved.
     *
     * @param configuration the configuration keys and values
     * @return this operation instance
     * @throws NullPointerException     if {@code configuration} is null
     * @throws IllegalArgumentException if {@code configuration} is empty, or contains {@code null} or blank keys/values
     */
    public PitestOperation pluginConfiguration(@NonNull Map<String, String> configuration) {
        ObjectTools.requireNotEmpty(configuration, "pluginConfiguration");
        for (var e : configuration.entrySet()) {
            pluginConfig_.add(e.getKey() + "=" + e.getValue());
        }
        return this;
    }

    /**
     * Return the list of custom plugin properties.
     *
     * @return the custom plugin properties.
     * @since 1.2
     */
    public Set<String> pluginConfiguration() {
        return pluginConfig_;
    }

    /**
     * Custom plugin property.
     * <p>
     * Duplicates are ignored, insertion order is preserved.
     *
     * @param key   the property key
     * @param value the property value
     * @return this operation instance
     * @throws NullPointerException     if {@code key} or {@code value} is null
     * @throws IllegalArgumentException if {@code key} or {@code value} is blank
     * @since 1.2
     */
    public PitestOperation pluginConfiguration(@NonNull String key, @NonNull String value) {
        TextTools.requireNotBlank(key, "pluginConfiguration key");
        TextTools.requireNotBlank(value, "pluginConfiguration value");
        pluginConfig_.add(key + "=" + value);
        return this;
    }

    /**
     * Project base.
     *
     * @param file the file
     * @return this operations instance
     * @throws NullPointerException     if {@code file} is null
     * @throws IllegalArgumentException if {@code file} is blank
     * @see #projectBase(File)
     * @see #projectBase(Path)
     */
    public PitestOperation projectBase(@NonNull String file) {
        return opt("--projectBase", file);
    }

    /**
     * Project base.
     *
     * @param file the file
     * @return this operations instance
     * @throws NullPointerException if {@code file} is null
     * @see #projectBase(String)
     * @see #projectBase(Path)
     */
    public PitestOperation projectBase(@NonNull File file) {
        ObjectTools.requireNonNull(file, "projectBase");
        return projectBase(file.getAbsolutePath());
    }

    /**
     * Project base.
     *
     * @param file the file
     * @return this operations instance
     * @throws NullPointerException if {@code file} is null
     * @see #projectBase(String)
     * @see #projectBase(File)
     */
    public PitestOperation projectBase(@NonNull Path file) {
        ObjectTools.requireNonNull(file, "projectBase");
        return projectBase(file.toFile());
    }

    /**
     * Output directory for the reports.
     *
     * @param dir the directory
     * @return this operation instance
     * @throws NullPointerException     if {@code dir} is null
     * @throws IllegalArgumentException if {@code dir} is blank
     * @see #reportDir(File)
     * @see #reportDir(Path)
     */
    public PitestOperation reportDir(@NonNull String dir) {
        return opt("--reportDir", dir);
    }

    /**
     * Output directory for the reports.
     *
     * @param dir the directory
     * @return this operation instance
     * @throws NullPointerException if {@code dir} is null
     * @see #reportDir(String)
     * @see #reportDir(Path)
     */
    public PitestOperation reportDir(@NonNull File dir) {
        ObjectTools.requireNonNull(dir, "reportDir");
        return reportDir(dir.getAbsolutePath());
    }

    /**
     * Output directory for the reports.
     *
     * @param dir the directory
     * @return this operation instance
     * @throws NullPointerException if {@code dir} is null
     * @see #reportDir(String)
     * @see #reportDir(File)
     */
    public PitestOperation reportDir(@NonNull Path dir) {
        ObjectTools.requireNonNull(dir, "reportDir");
        return reportDir(dir.toFile());
    }

    /**
     * Whether to ignore failing tests when computing coverage.
     * <p>
     * Default is {@code false}
     *
     * @param value {@code true} or {@code false}
     * @return this operation instance
     */
    public PitestOperation skipFailingTests(boolean value) {
        return optBool("--skipFailingTests", value);
    }

    /**
     * The folder(s) containing the source code.
     *
     * @param dirs one or more directories
     * @return this operation instance
     * @throws NullPointerException     if {@code dirs} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code dirs} is empty or contains empty elements
     * @see #sourceDirs(Collection)
     */
    public PitestOperation sourceDirs(@NonNull String... dirs) {
        ObjectTools.requireNotEmpty(dirs, "sourceDirs");
        return sourceDirs(List.of(dirs));
    }

    /**
     * The folder(s) containing the source code.
     *
     * @param dirs one or more directories
     * @return this operation instance
     * @throws NullPointerException     if {@code dirs} is null
     * @throws IllegalArgumentException if {@code dirs} is empty, or contains {@code null} elements
     * @see #sourceDirsFiles(Collection)
     */
    public PitestOperation sourceDirs(@NonNull File... dirs) {
        ObjectTools.requireNotEmpty(dirs, "sourceDirs");
        return sourceDirsFiles(List.of(dirs));
    }

    /**
     * The folder(s) containing the source code.
     *
     * @param dirs one or more directories
     * @return this operation instance
     * @throws NullPointerException     if {@code dirs} is null
     * @throws IllegalArgumentException if {@code dirs} is empty, or contains {@code null} elements
     * @see #sourceDirsPaths(Collection)
     */
    public PitestOperation sourceDirs(@NonNull Path... dirs) {
        ObjectTools.requireNotEmpty(dirs, "sourceDirs");
        return sourceDirsPaths(List.of(dirs));
    }

    /**
     * The folder(s) containing the source code.
     *
     * @param dirs the list of directories
     * @return this operation instance
     * @throws NullPointerException     if {@code dirs} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code dirs} is empty or contains blank elements
     * @see #sourceDirs(String...)
     */
    public PitestOperation sourceDirs(@NonNull Collection<String> dirs) {
        return optJoin(SOURCE_DIRS, dirs);
    }

    /**
     * The folder(s) containing the source code.
     *
     * @param dirs the list of directories
     * @return this operation instance
     * @throws NullPointerException     if {@code dirs} is null
     * @throws IllegalArgumentException if {@code dirs} is empty, or contains {@code null} elements
     * @see #sourceDirs(File...)
     */
    public PitestOperation sourceDirsFiles(@NonNull Collection<File> dirs) {
        return optFiles(SOURCE_DIRS, dirs);
    }

    /**
     * The folder(s) containing the source code.
     *
     * @param dirs the list of directories
     * @return this operation instance
     * @throws NullPointerException     if {@code dirs} is null
     * @throws IllegalArgumentException if {@code dirs} is empty, or contains {@code null} elements
     * @see #sourceDirs(Path...)
     */
    public PitestOperation sourceDirsPaths(@NonNull Collection<Path> dirs) {
        return optFiles(SOURCE_DIRS, CollectionTools.combinePathsToFiles(dirs));
    }

    /**
     * The classes to be mutated. This is expressed as a list of globs.
     * <p>
     * For example:
     * <p><ul>
     * <li>{@code com.mycompany.*}</li>
     * <li>{@code com.mycompany.package.*, com.mycompany.packageB.Foo, com.partner.*}</li>
     * </ul></p>
     *
     * @param values the list of target classes
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains blank elements
     * @see #targetClasses(String...)
     */
    public PitestOperation targetClasses(@NonNull Collection<String> values) {
        TextTools.requireNotBlank(values, "targetClasses");
        return optJoin("--targetClasses", values);
    }

    /**
     * The classes to be mutated. This is expressed as a list of globs.
     * <p>
     * For example:
     * <p><ul>
     * <li>{@code com.mycompany.*}</li>
     * <li>{@code com.mycompany.package.*, com.mycompany.packageB.Foo, com.partner.*}</li>
     * </ul></p>
     *
     * @param values one or more target classes
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains blank elements
     * @see #targetClasses(Collection)
     */
    public PitestOperation targetClasses(@NonNull String... values) {
        TextTools.requireNotBlank("targetClasses", values);
        return targetClasses(List.of(values));
    }

    /**
     * A list of globs can be supplied to this parameter to limit the tests available to be run.
     * If this parameter is not supplied then any test fixture that matched targetClasses may be used,
     * it is however recommended that this parameter is always explicitly set.
     * <p>
     * This parameter can be used to point PIT to a top level suite or suites. Custom suites such as
     * <a href="https://github.com/takari/takari-cpsuite"></a>ClassPathSuite</a> are supported.
     *
     * @param values the list of tests
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains blank elements
     * @see #targetTests(String...)
     */
    public PitestOperation targetTests(@NonNull Collection<String> values) {
        return optJoin("--targetTests", values);
    }

    /**
     * A list of globs can be supplied to this parameter to limit the tests available to be run.
     * If this parameter is not supplied then any test fixture that matched targetClasses may be used, it is however
     * recommended that this parameter is always explicitly set.
     * <p>
     * This parameter can be used to point PIT to a top level suite or suites. Custom suites such as
     * <a href="https://github.com/takari/takari-cpsuite"></a>ClassPathSuite</a> are supported.
     *
     * @param values one or more tests
     * @return this operation instance
     * @throws NullPointerException     if {@code values} is {@code null} or contains {@code null} elements
     * @throws IllegalArgumentException if {@code values} is empty or contains empty elements
     * @see #targetTests(Collection)
     */
    public PitestOperation targetTests(@NonNull String... values) {
        ObjectTools.requireNotEmpty(values, "targetTests");
        return targetTests(List.of(values));
    }

    /**
     * Test strength score below which to throw an error.
     * <p>
     * Threshold must be between 0 and 100.
     *
     * @param threshold the threshold
     * @return this operation instance
     */
    public PitestOperation testStrengthThreshold(int threshold) {
        validateThreshold("Test strength", threshold);
        options_.put("--testStrengthThreshold", String.valueOf(threshold));
        return this;
    }

    /**
     * The number of threads to use when mutation testing.
     *
     * @param threads the threads count
     * @return this operation instance
     */
    public PitestOperation threads(int threads) {
        options_.put("--threads", String.valueOf(threads));
        return this;
    }

    /**
     *
     * Number of decimal places for threshold comparisons.
     * <p>
     * Defaults to {@code 0}
     *
     * @param precision the precision
     * @return this operation instannce
     */
    public PitestOperation thresholdPrecision(int precision) {
        ObjectTools.requireNonNegative(precision, "thresholdPrecision");
        options_.put("--thresholdPrecision", String.valueOf(precision));
        return this;
    }

    /**
     * Constant amount of additional time to allow a test to run for (after the application of the timeoutFactor)
     * before considering it to be stuck in an infinite loop.
     * <p>
     * Defaults to {@code 4000}
     *
     * @param factor the factor amount
     * @return this operation instance
     */
    public PitestOperation timeoutConst(int factor) {
        options_.put("--timeoutConst", String.valueOf(factor));
        return this;
    }

    /**
     * A factor to apply to the normal runtime of a test when considering if it is stuck in an infinite loop.
     * <p>
     * Defaults to {@code 1.25}
     *
     * @param factor the factor
     * @return this operation instance
     */
    public PitestOperation timeoutFactor(double factor) {
        options_.put("--timeoutFactor", String.valueOf(factor));
        return this;
    }

    /**
     * By default, PIT will create a date and time stamped folder for its output
     * each time it is run. This can can make automation difficult, so the
     * behaviour can be suppressed by passing {@code false}.
     * <p>
     * Defaults to {@code false}
     *
     * @param value {@code true} or {@code false}
     * @return this operation instance
     */
    public PitestOperation timestampedReports(boolean value) {
        return optBool("--timestampedReports", value);
    }

    /**
     * Support large classpaths by creating a classpath jar.
     * <p>
     * Defaults to {@code false}
     *
     * @param value {@code true} or {@code false}
     * @return this operation instance
     */
    public PitestOperation useClasspathJar(boolean value) {
        return optBool("--useClasspathJar", value);
    }

    /**
     * Output verbose logging.
     * <p>
     * Defaults to {@code false}
     *
     * @param value {@code true} or {@code false}
     * @return this operation instance
     */
    public PitestOperation verbose(boolean value) {
        return optBool("--verbose", value);
    }

    /**
     * The verbosity of output.
     * <p>
     * Defaults to {@code Verbosity.DEFAULT}
     *
     * @param verbosity the verbosity
     * @return this operation instance
     * @throws NullPointerException if {@code verbosity} is null
     */
    public PitestOperation verbosity(Verbosity verbosity) {
        ObjectTools.requireNonNull(verbosity, "verbosity");
        options_.put("--verbosity", verbosity.name());
        return this;
    }

    /*
     * Builds the complete classpath from test and compile classpath jars,
     * plus the build directories.
     */
    private String buildClasspath() {
        // Combine test & compile classpath jars
        final String jarClasspath = ClasspathTools.joinClasspath(
                project_.testClasspathJars(),
                project_.compileClasspathJars(),
                project_.providedClasspathJars()
        );

        // Add build directories to the jar classpath
        return ClasspathTools.joinClasspath(
                jarClasspath,
                project_.buildMainDirectory().getAbsolutePath(),
                project_.buildTestDirectory().getAbsolutePath()
        );
    }

    // --key -> key
    private String normalizeKey(@NonNull String key) {
        return key.startsWith("--") ? key.substring(2) : key;
    }

    // Stores a non-blank string option
    private PitestOperation opt(@NonNull String key, String value) {
        TextTools.requireNotBlank(value, normalizeKey(key));
        options_.put(key, value);
        return this;
    }

    // Stores a boolean option unconditionally
    private PitestOperation optBool(@NonNull String key, boolean value) {
        options_.put(key, value ? TRUE : FALSE);
        return this;
    }

    // Converts File varargs → absolute-path collection option
    private PitestOperation optFiles(@NonNull String key, Collection<File> files) {
        ObjectTools.requireNotEmpty(files, normalizeKey(key));
        return optJoin(key, files.stream().map(File::getAbsolutePath).toList());
    }

    private PitestOperation optJoin(@NonNull String key, Collection<String> values) {
        TextTools.requireNotBlank(values, normalizeKey(key));
        options_.put(key, String.join(",", values.stream().toList()));
        return this;
    }

    private void validateThreshold(String label, int threshold) {
        if (threshold < 0 || threshold > 100) {
            throw new IllegalArgumentException(label + " threshold must be between 0 and 100.");
        }
    }

    /**
     * Supported output formats.
     */
    public enum OutputFormat {
        /**
         * CSV: Machine-readable format; like {@link #XML}, it only contains mutation results.
         */
        CSV,
        /**
         * HTML: Default format; includes line coverage data.
         */
        HTML,
        /**
         * XML: Machine-readable format; does not contain information about uncovered lines, only mutation results.
         */
        XML
    }

    /**
     * Verbosity of output.
     */
    public enum Verbosity {
        /**
         * No minion output capture, spinner is shown, logs at the info level.
         */
        DEFAULT,
        /**
         * No minion output capture, no spinner, logs at the info level (default).
         */
        NO_SPINNER,
        /**
         * No minion output capture, no spinner, only severe errors are logged.
         */
        QUIET,
        /**
         * No minion output capture, spinner is shown, only severe errors are logged.
         */
        QUIET_WITH_PROGRESS,
        /**
         * Captures minion output, no spinner, logs at the detailed level.
         */
        VERBOSE,
        /**
         * Captures minion output, spinner is shown, logs at the detailed level.
         */
        VERBOSE_NO_SPINNER
    }
}