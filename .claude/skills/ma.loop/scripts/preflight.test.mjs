import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { spawnSync } from 'node:child_process';

const script = fileURLToPath(new URL('./preflight.mjs', import.meta.url));
const AGENTS = ['ma-micronaut-writer', 'ma-micronaut-test-writer', 'ma-micronaut-reviewer', 'ma-lesson-reviewer'];
const BOOKS = ['ma-micronaut-conventions', 'ma-micronaut-test-conventions'];
const SKILLS = ['ma.loop', 'ma.merge', 'ma.commit', 'ma.jira.comment', 'ma.jira.retro', 'ma.jira.estimate.hh',
    'ma.sync', 'ma.incremental.review'];
const SUPPORT_FILES = ['ma.loop/lessons.md', 'ma.loop/references/cost-controls.md', 'ma.loop/references/stack.md',
    'ma.sync/scripts/sync-ma.mjs', 'ma.sync/scripts/sync-ma.test.mjs',
    'ma.sync/assets/lessons.template.md'];
const HOOK_FILES = ['.claude/hooks/path-guard.py', '.claude/skills/ma.loop/scripts/g1-spec-review-hook.mjs',
    '.claude/skills/ma.loop/scripts/run-close-hook.mjs'];
const HOST_FILES = ['AGENTS.md', '.codex/config.toml', '.codex/hooks.json', '.github/hooks/ma-loop.json',
    ...AGENTS.map((name) => `.codex/agents/${name}.toml`), ...AGENTS.map((name) => `.github/agents/${name}.agent.md`),
    ...[...BOOKS, ...SKILLS].map((name) => `.agents/skills/${name}/SKILL.md`)];
const LEARN = '.claude/skills/ma.loop/scripts/learn.mjs';
const RENDERER = '.claude/skills/ma.loop/scripts/render-agents.mjs';
const PROJECT_FILES = ['settings.gradle.kts', 'build.gradle.kts', 'gradle.properties', 'gradlew', 'gradlew.bat',
    'gradle/wrapper/gradle-wrapper.jar', 'gradle/wrapper/gradle-wrapper.properties', 'engine/build.gradle.kts',
    'api/build.gradle.kts', 'runner-protocol/build.gradle.kts', 'bot-runner/build.gradle.kts',
    'frontend/package-lock.json'];
const VERSION_CATALOG = 'gradle/libs.versions.toml';
const FRONTEND_MANIFEST = 'frontend/package.json';
const PASSING_TEST = "import test from 'node:test';\ntest('stub', () => {});\n";
const CLOSED_LOG = [
    '# sample ticket: none tier: LOW start: 2026-11-20T10:00Z status: done step: 10 loop: ma.loop@2026-11-20.1',
    '## Tasks', '- [x] T1 done', '## Evidence', 'LESSONS=OK', '## Report', 'Changed one file.', '## Retro', 'No friction.',
    'recurred: none', '',
].join('\n');

const GIT = spawnSync('/bin/sh', ['-c', 'command -v git'], { encoding: 'utf8' }).stdout.trim();

// A complete temporary repository that preflight accepts everywhere.
function repository(t) {
    const root = fs.mkdtempSync(path.join(os.tmpdir(), 'preflight-'));
    const home = fs.mkdtempSync(path.join(os.tmpdir(), 'preflight-home-'));
    t.after(() => [root, home].forEach((dir) => fs.rmSync(dir, { recursive: true, force: true })));
    assert.equal(spawnSync('git', ['init', '-q', root]).status, 0);
    const put = (file, text = 'fixture\n') => {
        fs.mkdirSync(path.dirname(path.join(root, file)), { recursive: true });
        fs.writeFileSync(path.join(root, file), text);
    };
    const remove = (file) => fs.rmSync(path.join(root, file), { recursive: true, force: true });
    const read = (file) => fs.readFileSync(path.join(root, file), 'utf8');
    BOOKS.forEach((book) => put(`.claude/skills/${book}/SKILL.md`, 'RULEBOOK: ma-micronaut@2026-01-01.1\n'));
    SKILLS.forEach((skill) => put(`.claude/skills/${skill}/SKILL.md`, 'LOOP: 2026-11-20.1\n'));
    SUPPORT_FILES.forEach((file) => put(`.claude/skills/${file}`));
    AGENTS.forEach((agent) => put(`.claude/agents/${agent}.md`, `---\nname: ${agent}\nskills:\n${BOOKS.map((book) => `  - ${book}`).join('\n')}\nmodel: sonnet\n---\nbody\n`));
    [...HOOK_FILES, ...HOST_FILES].forEach((file) => put(file));
    put(LEARN, 'console.log("LESSONS=OK");\n');
    put(RENDERER, 'console.log("RENDER=OK");\n');
    put('.claude/skills/ma.loop/scripts/learn.test.mjs', PASSING_TEST);
    put('.claude/skills/ma.loop/scripts/run-close-hook.test.mjs', PASSING_TEST);
    put('.claude/skills/ma.loop/scripts/lesson-decisions.test.mjs', PASSING_TEST);
    put('.claude/skills/ma.loop/scripts/g1-spec-review-hook.test.mjs', PASSING_TEST);
    put('.claude/skills/ma.loop/scripts/hook-wiring.test.mjs', PASSING_TEST);
    put('.claude/skills/ma.loop/scripts/hook-matrix.test.mjs', PASSING_TEST);
    put('.claude/skills/ma.loop/scripts/g1-hosts.test.mjs', PASSING_TEST);
    PROJECT_FILES.forEach((file) => put(file));
    put(VERSION_CATALOG, '[versions]\njava = "25"\n');
    const declareNode = (range) => put(FRONTEND_MANIFEST, JSON.stringify({ engines: { node: range } }));
    declareNode(`^${process.versions.node}`);
    // PATH holds only these tools, so the JDK of the machine has no effect.
    const bin = path.join(home, 'bin');
    fs.mkdirSync(bin);
    const installTool = (name, body) => fs.writeFileSync(path.join(bin, name), `#!/bin/sh\n${body}\n`, { mode: 0o755 });
    installTool('git', `exec '${GIT}' "$@"`);
    const breakGitListing = () => installTool('git', `[ "$1" = ls-files ] && exit 1\nexec '${GIT}' "$@"`);
    const installJava = (version) => installTool('java', `echo 'openjdk version "${version}" 2025-09-16 LTS' >&2`);
    installJava('25.0.1');
    const uninstallJava = () => fs.rmSync(path.join(bin, 'java'));
    const preflight = (args = [], { env = {}, cwd = root } = {}) => {
        // A nested `node --test` inside the runner would not report failures.
        const { LEARN_SCRIPT: _leak, NODE_TEST_CONTEXT: _context, ...inherited } = process.env;
        return spawnSync(process.execPath, [script, ...args], {
            cwd, encoding: 'utf8', env: { ...inherited, HOME: home, PATH: bin, ...env },
        });
    };
    return { root, home, put, remove, read, declareNode, installJava, uninstallJava, breakGitListing, preflight };
}

const firstLine = (result) => result.stdout.split('\n')[0];

test('a complete repository passes on the claude host', (t) => {
    const { preflight } = repository(t);
    const result = preflight();
    assert.equal(result.status, 0, result.stdout + result.stderr);
    assert.equal(firstLine(result), 'PREFLIGHT=OK module=all host=claude');
    assert.match(result.stdout, /^TESTS=OK learn\.test\.mjs$/m);
    assert.match(result.stdout, /^TESTS=OK run-close-hook\.test\.mjs$/m);
});

test('a complete repository passes for the codex, copilot and all hosts', (t) => {
    const { preflight } = repository(t);
    for (const host of ['codex', 'copilot', 'all']) {
        const result = preflight(['--host', host]);
        assert.equal(result.status, 0, `${host}: ${result.stdout}`);
        assert.equal(firstLine(result), `PREFLIGHT=OK module=all host=${host}`);
    }
});

test('an unknown module or host prints the usage and exits with 2', (t) => {
    const { preflight } = repository(t);
    for (const args of [['--module', 'nope'], ['--host', 'vim']]) {
        const result = preflight(args);
        assert.equal(result.status, 2);
        assert.match(result.stderr, /usage: preflight\.mjs \[--module all\|build\|engine\|api\|runner-protocol\|bot-runner\|frontend\] \[--host claude\|all\|codex\|copilot\]/);
        assert.equal(result.stdout, '');
    }
});

test('outside a git checkout the report is MISSING and names the checkout', (t) => {
    const bare = fs.mkdtempSync(path.join(os.tmpdir(), 'preflight-nogit-'));
    t.after(() => fs.rmSync(bare, { recursive: true, force: true }));
    const { preflight } = repository(t);
    const result = preflight([], { cwd: bare });
    assert.equal(result.status, 1);
    assert.equal(result.stdout, 'PREFLIGHT=MISSING module=all host=claude\nmissing  git checkout (run inside the repo)\n');
});

test('an empty repository lists the missing books, agents, hooks and scripts', (t) => {
    const empty = fs.mkdtempSync(path.join(os.tmpdir(), 'preflight-empty-'));
    t.after(() => fs.rmSync(empty, { recursive: true, force: true }));
    assert.equal(spawnSync('git', ['init', '-q', empty]).status, 0);
    const { preflight } = repository(t);
    const result = preflight([], { cwd: empty });
    assert.equal(result.status, 1);
    assert.equal(firstLine(result), 'PREFLIGHT=MISSING module=all host=claude');
    for (const line of ['missing  .claude/skills/ma-micronaut-conventions/SKILL.md', 'missing  .claude/agents/ma-micronaut-writer.md',
        'missing  .claude/hooks/path-guard.py', 'missing  .claude/skills/ma.loop/scripts/learn.mjs',
        'missing  .claude/skills/ma.loop/scripts/learn.test.mjs']) {
        assert.ok(result.stdout.includes(line + '\n'), line);
    }
});

test('a rulebook or skill without its version line is reported', (t) => {
    const { put, preflight } = repository(t);
    put('.claude/skills/ma-micronaut-conventions/SKILL.md', 'no version here\n');
    put('.claude/skills/ma.merge/SKILL.md', 'no version here either\n');
    const result = preflight();
    assert.equal(result.status, 1);
    assert.equal(firstLine(result), 'PREFLIGHT=MISSING module=all host=claude');
    assert.match(result.stdout, /^missing {2}RULEBOOK line in \.claude\/skills\/ma-micronaut-conventions\/SKILL\.md$/m);
    assert.match(result.stdout, /^missing {2}RULEBOOK\/LOOP\/SYNC version line in \.claude\/skills\/ma\.merge\/SKILL\.md$/m);
});

test('an agent without a skills list is stale and a skill it names must exist', (t) => {
    const { put, remove, preflight } = repository(t);
    put('.claude/agents/ma-micronaut-reviewer.md', '---\nname: ma-micronaut-reviewer\nmodel: sonnet\n---\nbody\n');
    put('.claude/agents/ma-micronaut-writer.md', '---\nname: ma-micronaut-writer\nskills:\n  - ma-micronaut-conventions\n  - ghost-book\nmodel: sonnet\n---\n');
    const result = preflight();
    assert.equal(result.status, 1);
    assert.match(result.stdout, /^missing {2}\.claude\/skills\/ghost-book\/SKILL\.md$/m);
    assert.match(result.stdout, /^stale {4}ma-micronaut-reviewer\.md has no skills: list \(rulebooks are not preloaded\)$/m);
    remove('.claude/agents/ma-micronaut-test-writer.md');
    assert.match(preflight().stdout, /^missing {2}\.claude\/agents\/ma-micronaut-test-writer\.md$/m);
});

test('a personal agent of the same name is reported as shadowing', (t) => {
    const { home, preflight } = repository(t);
    fs.mkdirSync(path.join(home, '.claude/agents'), { recursive: true });
    fs.writeFileSync(path.join(home, '.claude/agents/ma-micronaut-writer.md'), 'personal\n');
    const result = preflight();
    assert.equal(result.status, 1);
    assert.equal(firstLine(result), 'PREFLIGHT=STALE module=all host=claude');
    assert.match(result.stdout, /^stale {4}~\/\.claude\/agents\/ma-micronaut-writer\.md shadows the project agent; remove or align it$/m);
});

test('a failing lessons check is stale and quotes at most three error lines', (t) => {
    const { put, preflight } = repository(t);
    put(LEARN, 'console.log("LESSONS=FAIL");for (const n of [1, 2, 3, 4]) console.log(`error    problem ${n}`);process.exitCode = 1;\n');
    const result = preflight();
    assert.equal(result.status, 1);
    assert.match(result.stdout, /^stale {4}lessons ledger: error {4}problem 1; error {4}problem 2; error {4}problem 3$/m);
    assert.doesNotMatch(result.stdout, /problem 4/);
});

test('a failing lessons check without error lines falls back to its first line or a default', (t) => {
    const { put, preflight } = repository(t);
    put(LEARN, 'console.log("LESSONS=FAIL\\nmissing  ledger");process.exitCode = 1;\n');
    assert.match(preflight().stdout, /^stale {4}lessons ledger: LESSONS=FAIL$/m);
    put(LEARN, 'process.exitCode = 1;\n');
    assert.match(preflight().stdout, /^stale {4}lessons ledger: check failed$/m);
});

test('a failing loop regression test is stale with its first output lines', (t) => {
    const { put, preflight } = repository(t);
    put('.claude/skills/ma.loop/scripts/learn.test.mjs', "import test from 'node:test';\ntest('broken', () => { throw new Error('boom'); });\n");
    const result = preflight();
    assert.equal(result.status, 1);
    assert.match(result.stdout, /^stale {4}loop regression tests failed \(learn\.test\.mjs\): /m);
    assert.match(result.stdout, /^TESTS=OK run-close-hook\.test\.mjs$/m);
    assert.doesNotMatch(result.stdout, /TESTS=OK learn\.test\.mjs/);
});

test('the loop tests never inherit the LEARN_SCRIPT override of the caller', (t) => {
    const { put, preflight } = repository(t);
    put('.claude/skills/ma.loop/scripts/learn.test.mjs',
        "import test from 'node:test';\nimport assert from 'node:assert/strict';\n"
        + "test('no override', () => assert.equal(process.env.LEARN_SCRIPT, undefined));\n");
    const overridden = preflight([], { env: { LEARN_SCRIPT: '/elsewhere/learn.mjs' } });
    assert.equal(overridden.status, 0, overridden.stdout);
});

test('a finished run of the closing-contract loop version must be closed', (t) => {
    const { put, preflight } = repository(t);
    put('.claude/skills/ma.loop/lessons.md', '## Runs\n| 2026-11-20 | .claude/goal-runs/closed.md | LOW |\n\n## Lessons\n');
    put('.claude/goal-runs/closed.md', CLOSED_LOG);
    assert.equal(preflight().status, 0);
    put('.claude/goal-runs/open.md', CLOSED_LOG.replace('## Report\nChanged one file.\n', '## Report\n'));
    const result = preflight();
    assert.equal(result.status, 1);
    assert.match(result.stdout, /^stale {4}run open\.md is not closed \(finish steps 9-10\): .*## Report.*; no row under `## Runs`/m);
    assert.doesNotMatch(result.stdout, /run closed\.md/);
});

test('run logs from an older loop, without a loop version, or without a ledger are not judged', (t) => {
    const { put, remove, preflight } = repository(t);
    const open = CLOSED_LOG.replace('## Report\nChanged one file.\n', '## Report\n');
    put('.claude/goal-runs/older.md', open.replace('ma.loop@2026-11-20.1', 'ma.loop@2026-11-01.1'));
    put('.claude/goal-runs/unversioned.md', open.replace('loop: ma.loop@2026-11-20.1', ''));
    put('.claude/goal-runs/notes.txt', open);
    assert.equal(preflight().status, 0);
    put('.claude/goal-runs/current.md', open);
    remove('.claude/skills/ma.loop/lessons.md');
    const result = preflight();
    assert.doesNotMatch(result.stdout, /is not closed/);
    assert.match(result.stdout, /^missing {2}\.claude\/skills\/ma\.loop\/lessons\.md$/m);
});

test('host files are required per host and not for claude', (t) => {
    const { remove, preflight } = repository(t);
    remove('.codex/config.toml');
    remove('.github/hooks/ma-loop.json');
    assert.equal(preflight(['--host', 'claude']).status, 0);
    const codex = preflight(['--host', 'codex']);
    assert.match(codex.stdout, /^missing {2}\.codex\/config\.toml$/m);
    assert.doesNotMatch(codex.stdout, /ma-loop\.json/);
    const copilot = preflight(['--host', 'copilot']);
    assert.match(copilot.stdout, /^missing {2}\.github\/hooks\/ma-loop\.json$/m);
    assert.doesNotMatch(copilot.stdout, /config\.toml/);
    const all = preflight(['--host', 'all']);
    assert.match(all.stdout, /config\.toml/);
    assert.match(all.stdout, /ma-loop\.json/);
});

test('rendered adapters that drift from the agents make a non-claude host stale', (t) => {
    const { put, preflight } = repository(t);
    put(RENDERER, 'console.log("RENDER=DRIFT\\ndrift    .codex/config.toml\\ndrift    .github/agents/x.agent.md");process.exitCode = 1;\n');
    assert.equal(preflight(['--host', 'claude']).status, 0);
    const result = preflight(['--host', 'codex']);
    assert.equal(result.status, 1);
    assert.match(result.stdout, /^stale {4}rendered agent adapters differ from \.claude\/agents \(run render-agents\.mjs\): drift {4}\.codex\/config\.toml, drift {4}\.github\/agents\/x\.agent\.md$/m);
});

test('registered projects and a matching toolchain are reported as checked', (t) => {
    const { preflight } = repository(t);
    const result = preflight();
    assert.equal(result.status, 0, result.stdout);
    assert.match(result.stdout, /^STACK=OK every build manifest belongs to a registered project$/m);
    assert.match(result.stdout, /^TOOLCHAIN=OK java 25$/m);
    assert.ok(result.stdout.includes(`TOOLCHAIN=OK node ${process.versions.node}\n`));
});

test('a missing project file and a missing project directory are reported', (t) => {
    const { remove, preflight } = repository(t);
    remove('gradle/wrapper/gradle-wrapper.jar');
    remove('bot-runner');
    const result = preflight();
    assert.equal(firstLine(result), 'PREFLIGHT=MISSING module=all host=claude');
    assert.match(result.stdout, /^missing {2}gradle\/wrapper\/gradle-wrapper\.jar$/m);
    assert.match(result.stdout, /^missing {2}bot-runner\/$/m);
});

test('missing version declarations are reported as missing files', (t) => {
    const { remove, preflight } = repository(t);
    remove(VERSION_CATALOG);
    remove(FRONTEND_MANIFEST);
    const result = preflight();
    assert.equal(firstLine(result), 'PREFLIGHT=MISSING module=all host=claude');
    assert.match(result.stdout, /^missing {2}gradle\/libs\.versions\.toml$/m);
    assert.match(result.stdout, /^missing {2}frontend\/package\.json$/m);
    assert.doesNotMatch(result.stdout, /TOOLCHAIN=OK/);
});

test('a JDK other than the declared one is stale', (t) => {
    const { installJava, preflight } = repository(t);
    installJava('21.0.4');
    const result = preflight();
    assert.equal(firstLine(result), 'PREFLIGHT=STALE module=all host=claude');
    assert.match(result.stdout, /^stale {4}java on PATH is 21; gradle\/libs\.versions\.toml declares java 25$/m);
});

test('a missing JDK is stale', (t) => {
    const { uninstallJava, preflight } = repository(t);
    uninstallJava();
    assert.match(preflight().stdout, /^stale {4}java on PATH is missing; gradle\/libs\.versions\.toml declares java 25$/m);
});

test('a version catalog without a java version is stale', (t) => {
    const { put, preflight } = repository(t);
    put(VERSION_CATALOG, '[versions]\n');
    assert.match(preflight().stdout, /^stale {4}java on PATH is 25; gradle\/libs\.versions\.toml declares java nothing$/m);
});

test('any alternative of the declared Node.js range is accepted', (t) => {
    const { declareNode, preflight } = repository(t);
    for (const range of ['>=18.0.0', '^1.0.0 || >=18.0.0', `^1.0.0 || ^${process.versions.node}`]) {
        declareNode(range);
        assert.equal(preflight().status, 0, range);
    }
});

test('a Node.js outside the declared range is stale', (t) => {
    const { put, declareNode, preflight } = repository(t);
    const major = process.versions.node.split('.')[0];
    for (const range of ['^1.0.0', `^${major}.999.0`, '>=999.0.0', 'latest']) {
        declareNode(range);
        const result = preflight();
        assert.equal(result.status, 1, range);
        assert.ok(result.stdout.includes(`stale    node is ${process.versions.node}; frontend/package.json declares node ${range}\n`), range);
    }
    put(FRONTEND_MANIFEST, '{}');
    assert.match(preflight().stdout, /declares node nothing$/m);
});

test('a frontend manifest that is not valid JSON is stale', (t) => {
    const { put, preflight } = repository(t);
    put(FRONTEND_MANIFEST, '<<<<<<< HEAD\n{}\n');
    const result = preflight();
    assert.equal(firstLine(result), 'PREFLIGHT=STALE module=all host=claude');
    assert.match(result.stdout, /^stale {4}frontend\/package\.json is not valid JSON$/m);
});

test('a failing file listing is stale', (t) => {
    const { breakGitListing, preflight } = repository(t);
    breakGitListing();
    const result = preflight();
    assert.equal(firstLine(result), 'PREFLIGHT=STALE module=all host=claude');
    assert.match(result.stdout, /^stale {4}git ls-files failed; build manifests cannot be checked$/m);
    assert.doesNotMatch(result.stdout, /STACK=OK/);
});

test('a build manifest without a registered project is stale', (t) => {
    const { put, preflight } = repository(t);
    put('tools/build.gradle.kts');
    const result = preflight();
    assert.equal(result.status, 1);
    assert.equal(firstLine(result), 'PREFLIGHT=STALE module=all host=claude');
    assert.match(result.stdout, /^stale {4}tools\/build\.gradle\.kts not covered by PROJECTS in preflight\.mjs; register the projects and update stack\.md$/m);
    assert.doesNotMatch(result.stdout, /STACK=OK/);
});

test('an ignored build manifest does not count as a project', (t) => {
    const { put, preflight } = repository(t);
    put('.gitignore', 'node_modules/\n');
    put('node_modules/pkg/package.json');
    assert.equal(preflight().status, 0);
});
