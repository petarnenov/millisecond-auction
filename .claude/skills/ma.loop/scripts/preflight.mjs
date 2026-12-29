#!/usr/bin/env node
// ma.loop pre-flight: agents, rulebooks, toolchain; usage in SKILL.md.
// First line PREFLIGHT=OK|MISSING|STALE; exit 0 only when OK.
import { spawnSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { parseArgs } from 'node:util';
import { hookMatrix, formatHookMatrix } from './hook-matrix.mjs';
import { closingGaps, requiresAdrReview } from './run-close-hook.mjs';

const AGENTS = ['ma-micronaut-writer', 'ma-micronaut-test-writer', 'ma-micronaut-reviewer', 'ma-lesson-reviewer'];
const BOOKS = ['ma-micronaut-conventions', 'ma-micronaut-test-conventions'];
const LOOP_FILES = ['ma.loop/SKILL.md', 'ma.loop/lessons.md', 'ma.loop/references/cost-controls.md',
    'ma.loop/references/stack.md', 'ma.merge/SKILL.md', 'ma.commit/SKILL.md',
    'ma.jira.comment/SKILL.md', 'ma.jira.retro/SKILL.md', 'ma.jira.estimate.hh/SKILL.md',
    'ma.sync/SKILL.md', 'ma.sync/scripts/sync-ma.mjs', 'ma.sync/scripts/sync-ma.test.mjs',
    'ma.sync/assets/lessons.template.md', 'ma.incremental.review/SKILL.md'];
const HOOK_FILES = ['.claude/hooks/path-guard.py', '.claude/skills/ma.loop/scripts/g1-spec-review-hook.mjs',
    '.claude/skills/ma.loop/scripts/run-close-hook.mjs'];
const RENDERER = '.claude/skills/ma.loop/scripts/render-agents.mjs';
const LEARN = '.claude/skills/ma.loop/scripts/learn.mjs';
const LOOP_TESTS = ['.claude/skills/ma.loop/scripts/learn.test.mjs', '.claude/skills/ma.loop/scripts/run-close-hook.test.mjs',
    '.claude/skills/ma.loop/scripts/lesson-decisions.test.mjs',
    '.claude/skills/ma.loop/scripts/g1-spec-review-hook.test.mjs',
    '.claude/skills/ma.loop/scripts/hook-wiring.test.mjs',
    '.claude/skills/ma.loop/scripts/hook-matrix.test.mjs',
    '.claude/skills/ma.loop/scripts/g1-hosts.test.mjs'];
const LEDGER = '.claude/skills/ma.loop/lessons.md';
const RUN_LOGS = '.claude/goal-runs';
// Runs from this loop version on carry the closing contract;
// older logs predate it and are not judged.
const CLOSING_CONTRACT_SINCE = '2026-11-20.1';
// Files each non-Claude host needs; rendered adapters are drift-checked.
const HOST_FILES = {
    codex: ['AGENTS.md', '.codex/config.toml', '.codex/hooks.json', ...AGENTS.map((a) => `.codex/agents/${a}.toml`),
        ...BOOKS.map((b) => `.agents/skills/${b}/SKILL.md`), '.agents/skills/ma.loop/SKILL.md',
        '.agents/skills/ma.merge/SKILL.md', '.agents/skills/ma.commit/SKILL.md', '.agents/skills/ma.jira.comment/SKILL.md',
        '.agents/skills/ma.jira.retro/SKILL.md', '.agents/skills/ma.jira.estimate.hh/SKILL.md',
        '.agents/skills/ma.sync/SKILL.md',
        '.agents/skills/ma.incremental.review/SKILL.md'],
    copilot: ['AGENTS.md', '.github/hooks/ma-loop.json', ...AGENTS.map((a) => `.github/agents/${a}.agent.md`)],
};
const VERSION_CATALOG = 'gradle/libs.versions.toml';
const FRONTEND_MANIFEST = 'frontend/package.json';
// One entry per project: name -> { dir, files }.
const PROJECTS = {
    build: { dir: '.', files: ['settings.gradle.kts', 'build.gradle.kts', 'gradle.properties', VERSION_CATALOG,
        'gradlew', 'gradlew.bat', 'gradle/wrapper/gradle-wrapper.jar', 'gradle/wrapper/gradle-wrapper.properties'] },
    engine: { dir: 'engine', files: ['build.gradle.kts'] },
    api: { dir: 'api', files: ['build.gradle.kts'] },
    'runner-protocol': { dir: 'runner-protocol', files: ['build.gradle.kts'] },
    'bot-runner': { dir: 'bot-runner', files: ['build.gradle.kts'] },
    frontend: { dir: 'frontend', files: ['package.json', 'package-lock.json'] },
};
const BUILD_MANIFESTS = ['pom.xml', 'build.gradle', 'build.gradle.kts', 'package.json'];
const VERSION_LINE = /^(?:RULEBOOK|LOOP|SYNC): (\S+)$/m;
const REQUIRED_NODE_MAJOR = 18;

const isFile = (file) => fs.existsSync(file) && fs.statSync(file).isFile();
const isDir = (dir) => fs.existsSync(dir) && fs.statSync(dir).isDirectory();
const versionOf = (file) => (fs.readFileSync(file, 'utf8').match(VERSION_LINE) || [])[1] ?? null;

// The `skills:` list of a Claude agent's frontmatter.
function frontmatterSkills(agentFile) {
    const skills = [];
    let inList = false;
    for (const line of fs.readFileSync(agentFile, 'utf8').split('---')[1].split(/\r?\n/)) {
        if (line.startsWith('skills:')) {
            inList = true;
        } else if (inList && line.trimStart().startsWith('- ')) {
            skills.push(line.split('- ')[1].trim());
        } else {
            inList = false;
        }
    }
    return skills;
}

class Report {
    constructor(root) {
        this.root = root;
        this.missing = [];
        this.stale = [];
        this.checks = [];
    }

    require(file) {
        if (isFile(file)) {
            return true;
        }
        this.missing.push('missing  ' + path.relative(this.root, file));
        return false;
    }
}

function checkBooks(root, report) {
    for (const book of BOOKS) {
        const file = path.join(root, '.claude/skills', book, 'SKILL.md');
        if (report.require(file) && versionOf(file) === null) {
            report.missing.push('missing  RULEBOOK line in ' + path.relative(root, file));
        }
    }
    for (const name of LOOP_FILES) {
        const file = path.join(root, '.claude/skills', name);
        if (report.require(file) && name.endsWith('SKILL.md') && versionOf(file) === null) {
            report.missing.push('missing  RULEBOOK/LOOP/SYNC version line in ' + path.relative(root, file));
        }
    }
}

function checkAgents(root, report) {
    for (const agent of AGENTS) {
        const agentFile = path.join(root, '.claude/agents', agent + '.md');
        if (!report.require(agentFile)) {
            continue;
        }
        const skills = frontmatterSkills(agentFile);
        if (!skills.length) {
            report.stale.push(`stale    ${agent}.md has no skills: list (rulebooks are not preloaded)`);
        }
        for (const skill of skills) {
            report.require(path.join(root, '.claude/skills', skill, 'SKILL.md'));
        }
    }
    HOOK_FILES.forEach((file) => report.require(path.join(root, file)));
}

// A personal agent of the same name would shadow the project one.
function checkShadowing(report) {
    const home = process.env.HOME || '';
    for (const agent of AGENTS) {
        const personal = path.join(home, '.claude/agents', agent + '.md');
        if (isFile(personal)) {
            report.stale.push(`stale    ~/.claude/agents/${agent}.md shadows the project agent; remove or align it`);
        }
    }
}

// Host hooks need a supported Node executable on PATH.
function checkNode(report) {
    const major = Number((process.versions.node.match(/^(\d+)/) || [])[1]);
    if (major < REQUIRED_NODE_MAJOR) {
        report.stale.push(`stale    node ${process.versions.node} on PATH; the G1 hook needs node >= ${REQUIRED_NODE_MAJOR}`);
    }
}

// The JDK and Node.js in use must match what the build files declare.
function checkToolchain(root, report) {
    const catalog = path.join(root, VERSION_CATALOG);
    if (isFile(catalog)) {
        checkJava(fs.readFileSync(catalog, 'utf8'), report);
    }
    const manifest = path.join(root, FRONTEND_MANIFEST);
    if (isFile(manifest)) {
        checkFrontendNode(parseJson(fs.readFileSync(manifest, 'utf8')), report);
    }
}

function parseJson(text) {
    try {
        return JSON.parse(text);
    } catch {
        return null;
    }
}

function checkJava(catalog, report) {
    const declared = (catalog.match(/^java = "(\d+)"$/m) || [])[1] ?? 'nothing';
    const run = spawnSync('java', ['-version'], { encoding: 'utf8' });
    const installed = ((run.stderr || '').match(/version "(\d+)/) || [])[1] ?? 'missing';
    if (installed === declared) {
        report.checks.push(`TOOLCHAIN=OK java ${installed}`);
    } else {
        report.stale.push(`stale    java on PATH is ${installed}; ${VERSION_CATALOG} declares java ${declared}`);
    }
}

function checkFrontendNode(manifest, report) {
    if (manifest === null) {
        report.stale.push(`stale    ${FRONTEND_MANIFEST} is not valid JSON`);
        return;
    }
    const range = manifest.engines?.node ?? 'nothing';
    const running = process.versions.node;
    if (satisfies(running, range)) {
        report.checks.push(`TOOLCHAIN=OK node ${running}`);
    } else {
        report.stale.push(`stale    node is ${running}; ${FRONTEND_MANIFEST} declares node ${range}`);
    }
}

// Supports the two forms that engines.node uses: ^a.b.c and >=a.b.c.
function satisfies(version, range) {
    return range.split('||').map((part) => part.trim()).some((part) => {
        const [, operator, minimum] = part.match(/^(\^|>=)(\d+\.\d+\.\d+)$/) || [];
        const sameMajor = operator === '^' && majorOf(version) === majorOf(minimum);
        return (operator === '>=' || sameMajor) && atLeast(version, minimum);
    });
}

const majorOf = (version) => version.split('.')[0];

// A build manifest outside the registered projects is a stale package.
function checkStack(root, report) {
    const listed = spawnSync('git', ['ls-files', '-z', '--cached', '--others', '--exclude-standard'], { cwd: root, encoding: 'utf8' });
    if (listed.status !== 0) {
        report.stale.push('stale    git ls-files failed; build manifests cannot be checked');
        return;
    }
    const registered = Object.values(PROJECTS).flatMap(({ dir, files }) => files.map((name) => path.posix.join(dir, name)));
    const manifests = listed.stdout.split('\0')
        .filter((file) => BUILD_MANIFESTS.includes(path.basename(file)) && !registered.includes(file));
    if (manifests.length) {
        report.stale.push(`stale    ${manifests.join(', ')} not covered by PROJECTS in preflight.mjs; register the projects and update stack.md`);
    } else {
        report.checks.push('STACK=OK every build manifest belongs to a registered project');
    }
}

function checkProjects(root, projects, report) {
    for (const { dir, files } of projects) {
        if (!isDir(path.join(root, dir))) {
            report.missing.push('missing  ' + dir + '/');
            continue;
        }
        files.forEach((name) => report.require(path.join(root, dir, name)));
    }
}

// The ledger must match the books and run logs, or learning stops.
function checkLessons(root, report) {
    const script = path.join(root, LEARN);
    if (!report.require(script)) {
        return;
    }
    const run = spawnSync(process.execPath, [script, 'check'], { encoding: 'utf8', cwd: root });
    const text = (run.stdout || run.stderr || '').trim();
    if (run.status !== 0) {
        const problems = text.split('\n').filter((line) => line.startsWith('error')).slice(0, 3);
        report.stale.push('stale    lessons ledger: ' + (problems.join('; ') || text.split('\n')[0] || 'check failed'));
    }
}

// Runs on every host; the tests use temporary repositories only.
// Never inherit the test-only LEARN_SCRIPT override from the caller.
function checkLoopTests(root, report) {
    const env = { ...process.env };
    delete env.LEARN_SCRIPT;
    for (const test of LOOP_TESTS.map((file) => path.join(root, file))) {
        if (!report.require(test)) continue;
        const result = spawnSync(process.execPath, ['--test', test], {
            cwd: root, encoding: 'utf8', env, timeout: 60000,
        });
        if (result.status !== 0) {
            const detail = (result.stderr || result.stdout || result.error?.message || 'test process failed').trim();
            report.stale.push(`stale    loop regression tests failed (${path.basename(test)}): `
                + detail.split('\n').slice(0, 3).join(' '));
        } else {
            report.checks.push(`TESTS=OK ${path.basename(test)}`);
        }
    }
}

const loopVersion = (header) => (header.match(/\bloop: ma\.loop@(\S+)/) || [])[1];
const atLeast = (version, since) => version.localeCompare(since, 'en', { numeric: true }) >= 0;

// A finished run without its closing steps is unfinished work; this
// catches it on every host, including Copilot, which has no Stop hook.
function checkRunClosing(root, report) {
    const dir = path.join(root, RUN_LOGS);
    const ledgerFile = path.join(root, LEDGER);
    if (!fs.existsSync(dir) || !isFile(ledgerFile)) return;
    const ledger = fs.readFileSync(ledgerFile, 'utf8');
    for (const name of fs.readdirSync(dir).filter((file) => file.endsWith('.md')).sort()) {
        const text = fs.readFileSync(path.join(dir, name), 'utf8');
        const version = loopVersion(text.split('\n', 1)[0]);
        if (!version || !atLeast(version, CLOSING_CONTRACT_SINCE)) continue;
        const gaps = closingGaps(name, text, ledger, { adrRequired: requiresAdrReview(root, text) });
        if (gaps.length) {
            report.stale.push(`stale    run ${name} is not closed (finish steps 9-10): ${gaps.join('; ')}`);
        }
    }
}

function checkHosts(root, host, report) {
    const hosts = host === 'all' ? Object.keys(HOST_FILES) : host === 'claude' ? [] : [host];
    for (const name of hosts) {
        HOST_FILES[name].forEach((file) => report.require(path.join(root, file)));
    }
    if (!hosts.length) {
        return;
    }
    const render = spawnSync(process.execPath, [path.join(root, RENDERER), '--check'], { encoding: 'utf8' });
    if (render.status !== 0) {
        report.stale.push('stale    rendered agent adapters differ from .claude/agents (run render-agents.mjs): '
            + (render.stdout || render.stderr).trim().split('\n').slice(1).join(', '));
    }
}

function main() {
    const { values: args } = parseArgs({
        options: { hooks: { type: 'boolean', default: false }, module: { type: 'string', default: 'all' }, host: { type: 'string', default: 'claude' } },
    });
    const known = ['all', ...Object.keys(PROJECTS)];
    const knownHosts = ['claude', 'all', ...Object.keys(HOST_FILES)];
    if (!known.includes(args.module) || !knownHosts.includes(args.host)) {
        console.error('usage: preflight.mjs [--module ' + known.join('|') + '] [--host ' + knownHosts.join('|') + ']');
        return 2;
    }
    const heading = `module=${args.module} host=${args.host}`;
    const top = spawnSync('git', ['rev-parse', '--show-toplevel'], { encoding: 'utf8' });
    if (top.status !== 0) {
        console.log(`PREFLIGHT=MISSING ${heading}\nmissing  git checkout (run inside the repo)`);
        return 1;
    }
    const root = top.stdout.trim();
    if (args.hooks) {
        const { ok, lines } = formatHookMatrix(hookMatrix(root));
        lines.forEach((line) => console.log(line));
        return ok ? 0 : 1;
    }
    const projects = args.module === 'all' ? Object.values(PROJECTS) : [PROJECTS[args.module]];
    const report = new Report(root);
    checkBooks(root, report);
    checkAgents(root, report);
    checkLessons(root, report);
    checkLoopTests(root, report);
    checkRunClosing(root, report);
    checkShadowing(report);
    checkNode(report);
    checkHosts(root, args.host, report);
    checkToolchain(root, report);
    checkStack(root, report);
    checkProjects(root, projects, report);
    const status = report.missing.length ? 'MISSING' : report.stale.length ? 'STALE' : 'OK';
    console.log(`PREFLIGHT=${status} ${heading}`);
    [...report.missing, ...report.stale, ...report.checks].forEach((line) => console.log(line));
    return status === 'OK' ? 0 : 1;
}

process.exitCode = main();
