export const meta = {
  name: 'validate-change',
  description: 'Validate the current branch: gates, reason-first review, verified findings, optional E2E, merge verdict',
  whenToUse: 'Before squash-merging a branch or opening its PR. Args: {base?: "parent branch for a stacked branch", emulator?: "serial to run the affected E2E checks"}',
  phases: [
    { title: 'Gates', detail: 'spotless, detekt, architectureCheck, unit tests, androidTest compile' },
    { title: 'Understand', detail: 'intent, blast radius, risk, affected E2E checks' },
    { title: 'Review', detail: 'risk-sized reviewers, one per lens' },
    { title: 'Verify', detail: 'one refuter per reviewer' },
    { title: 'E2E', detail: 'affected checks once, --repeat 3 only for added or changed checks' },
  ],
}

// Read-only contract shared by every agent: this workflow validates; it never changes the branch.
const READ_ONLY = 'Do not edit, commit, push, merge or delete anything. Leave the working tree exactly as you found it.'
const base = (args && args.base) || 'origin/main'
const emulator = args && args.emulator
const shellArg = value => "'" + value.replace(/'/g, "'\\''") + "'"
const e2eSelector = `scripts/qa-e2e.sh --changed ${shellArg(base)}`

const GATES = {
  type: 'object',
  properties: {
    passed: { type: 'boolean' },
    failures: { type: 'array', items: { type: 'string' } },
  },
  required: ['passed', 'failures'],
}
const UNDERSTANDING = {
  type: 'object',
  properties: {
    branch: { type: 'string' },
    intent: { type: 'string', description: 'What should be true after this change that was not before' },
    intentMatchesCode: { type: 'boolean' },
    risk: { type: 'string', enum: ['trivial', 'normal', 'high'] },
    riskReason: { type: 'string' },
    lenses: { type: 'array', items: { type: 'string' }, description: 'Review lenses that fit this change' },
    blastRadius: { type: 'string', description: 'Callers, persisted state/wire formats, tests covering and missing' },
    e2eClasses: { type: 'array', items: { type: 'string' }, description: 'E2E check classes selected by qa-e2e.sh --changed' },
    e2eSelectionError: { type: 'string', description: 'Selector error, or an empty string on success' },
  },
  required: ['branch', 'intent', 'intentMatchesCode', 'risk', 'riskReason', 'lenses', 'blastRadius', 'e2eClasses', 'e2eSelectionError'],
}
const FINDINGS = {
  type: 'object',
  properties: {
    findings: {
      type: 'array',
      items: {
        type: 'object',
        properties: {
          id: { type: 'string' },
          severity: { type: 'string', enum: ['critical', 'major', 'minor', 'nitpick'] },
          location: { type: 'string', description: 'file:line' },
          scenario: { type: 'string', description: 'inputs/state/timing -> wrong result' },
          fix: { type: 'string' },
        },
        required: ['id', 'severity', 'location', 'scenario', 'fix'],
      },
    },
    notChecked: { type: 'array', items: { type: 'string' } },
  },
  required: ['findings', 'notChecked'],
}
const VERDICTS = {
  type: 'object',
  properties: {
    verdicts: {
      type: 'array',
      items: {
        type: 'object',
        properties: {
          id: { type: 'string' },
          status: { type: 'string', enum: ['confirmed', 'plausible', 'refuted'] },
          severity: { type: 'string', enum: ['critical', 'major', 'minor', 'nitpick'] },
          evidence: { type: 'string' },
        },
        required: ['id', 'status', 'severity', 'evidence'],
      },
    },
  },
  required: ['verdicts'],
}
const E2E = {
  type: 'object',
  properties: {
    passed: { type: 'boolean' },
    summary: { type: 'string' },
    artifacts: { type: 'string' },
  },
  required: ['passed', 'summary', 'artifacts'],
}

// 1. Gates — nothing else is worth reviewing on a branch that does not build or pass its tests.
phase('Gates')
const gates = await agent(
  `Run from the repository root: ./gradlew spotlessCheck detekt architectureCheck test compileDebugAndroidTestKotlin
Report passed=true only if the build succeeds. For each failure give the task, rule or test, and file:line. ${READ_ONLY}`,
  { label: 'gates', schema: GATES, effort: 'low' },
)
if (!gates || !gates.passed) {
  return { verdict: 'blocked', reason: 'gates failed', gates }
}

// 2. Understand — intent, blast radius and risk decide how much review the change gets.
phase('Understand')
const u = await agent(
  `Follow steps 2 and 3 of .claude/commands/review-pr.md with BASE=${base}: state the change's intent from its commits,
spec/doc diff and tests, check the code does that (no more, no less), and map its blast radius.
Rate risk: trivial = docs/comments/tooling only, no app or test code; high = touches concurrency, lifecycle, services/workers,
persistence (Room, DataStore, backup, rule export) or migrations; otherwise normal.
Pick the lenses from review-pr.md step 4 that fit this change. Run ${e2eSelector} --dry-run
and report the selected E2E classes, or an empty list if the command reports no selection. Report any selector error.
${READ_ONLY}`,
  { label: 'understand', schema: UNDERSTANDING },
)
if (!u) return { verdict: 'blocked', reason: 'could not analyze the change', gates }
if (u.e2eSelectionError) return { verdict: 'blocked', reason: u.e2eSelectionError, gates }

let reviewers = []
if (u.risk === 'normal') {
  reviewers = [{ key: 'all', lenses: u.lenses }]
} else if (u.risk === 'high') {
  const lenses = u.lenses.length ? u.lenses : ['Lifecycle', 'Concurrency & retries', 'Data over time']
  // At most three reviewers; spread the lenses across them so none is dropped.
  const n = Math.min(3, lenses.length)
  reviewers = Array.from({ length: n }, (_, i) => ({ key: `r${i + 1}`, lenses: lenses.filter((_, j) => j % n === i) }))
}
log(`Risk ${u.risk} (${u.riskReason}); ${reviewers.length} reviewer(s)`)

// 3–4. Review and verify — each reviewer's findings are refuted as soon as that reviewer finishes.
const reviewed = await pipeline(
  reviewers,
  r => agent(
    `Review the branch against BASE=${base}, following steps 4 and 5 of .claude/commands/review-pr.md.
Change intent: ${u.intent}
Blast radius: ${u.blastRadius}
Focus on these lenses: ${r.lenses.join(', ')}. Form failure hypotheses specific to this change, prove or drop each by
reading the code path end to end (or running a targeted unit test), then sweep docs/guides/review-checklist.md for the
sections this diff touches. Report only findings with a concrete failure scenario; prefix ids with "${r.key}-".
List what you could not verify under notChecked. ${READ_ONLY}`,
    { label: `review:${r.key}`, phase: 'Review', schema: FINDINGS },
  ),
  (found, r) => {
    if (!found) return null
    if (!found.findings.length) return { findings: [], verdicts: [], notChecked: found.notChecked }
    return agent(
      `Try to refute each finding below against the code on this branch (BASE=${base}). Read the cited code and its callers;
run a targeted test if that settles it. Mark confirmed only if you traced or reproduced the failure, plausible if it depends
on device or timing (say on what), refuted otherwise. Re-rate severity if the impact differs. Return one verdict per id.
${READ_ONLY}
Findings: ${JSON.stringify(found.findings)}`,
      { label: `verify:${r.key}`, phase: 'Verify', schema: VERDICTS },
    ).then(v => ({ findings: found.findings, verdicts: v ? v.verdicts : [], notChecked: found.notChecked }))
  },
)

const notChecked = []
const kept = []
let lostReviews = 0
for (const r of reviewed) {
  if (!r) { lostReviews++; continue }
  notChecked.push(...r.notChecked)
  for (const f of r.findings) {
    const v = r.verdicts.find(x => x.id === f.id)
    // A finding without a verdict stays, marked unverified: missing is not the same as refuted.
    if (!v) kept.push({ ...f, status: 'unverified', evidence: '' })
    else if (v.status !== 'refuted') kept.push({ ...f, severity: v.severity, status: v.status, evidence: v.evidence })
  }
}
if (lostReviews) notChecked.push(`${lostReviews} reviewer(s) failed to return; their lenses were not reviewed`)
if (u.risk === 'trivial') notChecked.push('Review skipped: trivial change (docs/tooling only)')

// 5. E2E — validate the branch selection here. The full suite runs once on main after each batch of merges.
let e2e = null
if (u.e2eClasses.length && emulator) {
  phase('E2E')
  e2e = await agent(
    `Run ANDROID_SERIAL=${shellArg(emulator)} ${e2eSelector} once for all affected classes.
Use ${e2eSelector} --dry-run to identify the classes selected by their own existing *E2ETest.kt path.
If any checks were added or changed that way, run only those classes with
ANDROID_SERIAL=${shellArg(emulator)} scripts/qa-e2e.sh --repeat 3 <comma-separated classes>.
passed=true only if every required run passed. On a failure, summarize the first assertion and point to its
build/e2e/<timestamp> folder; do not try to fix anything. ${READ_ONLY}`,
    { label: 'e2e', schema: E2E },
  )
  if (!e2e) notChecked.push('E2E run failed to report')
} else if (u.e2eClasses.length) {
  notChecked.push(`E2E not run (no emulator given): ${u.e2eClasses.join(', ')}`)
}

// 6. Verdict — computed here, not by a model, so the same evidence always gives the same answer.
const has = sev => kept.some(f => f.severity === sev)
let verdict = 'approved'
if (has('critical') || (e2e && !e2e.passed)) verdict = 'blocked'
else if (has('major') || !u.intentMatchesCode) verdict = 'changes requested'
else if (has('minor')) verdict = 'approved with minor comments'

const nextStep = verdict.startsWith('approved')
  ? `Your call: squash-merge locally (git checkout main && git merge --squash ${u.branch} && git commit), or open a PR with /ship.`
  : 'Fix the confirmed findings on this branch (rebase any branch stacked on it), then run validate-change again.'

return {
  verdict,
  branch: u.branch,
  base,
  intent: u.intent,
  intentMatchesCode: u.intentMatchesCode,
  risk: `${u.risk}: ${u.riskReason}`,
  findings: kept,
  e2e,
  notChecked,
  nextStep,
}
