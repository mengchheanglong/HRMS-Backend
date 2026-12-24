# Development workflow

## 1. Branches

- `main` is always deployable. Changes arrive only through pull requests.
- Name: `<type>/<module>-<short-name>`, for example `feature/leave-approval`.
- Keep branches short: aim to merge within three days. Rebase on `main` daily.
- Use the same branch name in both repositories when a feature needs both.

## 2. Commits

Conventional Commits with the module as the scope:

```
feat(leave): approve a leave request
fix(leave): release reservation on cancel
docs(training): add certificate endpoint
test(auth): cover revoked session
```

## 3. Pull requests

One module and one topic each; aim for under 400 changed lines. The description says:

1. The requirement IDs covered, for example `FR-HRMS-10-05`.
2. What changed and how it was tested.
3. Contract changes, or "none".
4. New migrations, or "none".
5. The matching frontend pull request, if there is one.

At least one other member approves. Authorization, file, leave ledger and published-list code needs a second reviewer. Changes to shared files also need the reviewer in [module-ownership.md](module-ownership.md#6-shared-files). CI must pass. Use squash merge.

**Recommended GitHub settings for `main`:** require a pull request, one approval and passing checks; block force pushes and deletion.

## 4. Changing the API contract

The feature file is the contract between the two repositories.

1. Open a pull request that changes only `docs/features/<module>.md`, and `docs/api-index.md` if a path changed.
2. The people who use the endpoint approve it.
3. Implement the backend, then the frontend.

| Change | Order |
| --- | --- |
| Compatible (new endpoint, new optional field) | Backend first, frontend when ready |
| Breaking (rename, remove, retype, new required field) | Add the new form, move the frontend, then remove the old form |

The frontend can start as soon as step 2 is done by using mock data that matches the feature file.

## 5. Working on a feature

1. Read your feature file and note the interfaces it consumes.
2. Write the migration.
3. Build one vertical slice: one endpoint, its rules, its tests and its screen. Merge it.
4. Repeat for the next endpoint. Do not deliver a whole module in one pull request.
5. Name the requirement IDs in the pull request and test names. [requirements.md](requirements.md) shows where each one belongs.

## 6. Definition of done

- [ ] Behaviour matches the feature file, including error codes
- [ ] `@PreAuthorize` and scope checks are in place and tested
- [ ] Rules have unit tests; endpoints have integration tests with requirement IDs
- [ ] Audit entries are written where the feature file lists them
- [ ] Notifications are sent where listed, without sensitive data
- [ ] Swagger shows correct requests, responses and errors
- [ ] No secrets, real personal data or salary values in code, logs or fixtures
- [ ] The screen works on desktop and mobile, with a keyboard
- [ ] `./mvnw verify` passes in CI

## 7. Evidence

The project is judged on evidence as well as on code. Keep these up to date from week 1, without real personal data:

- Test results with date, commit, fixture and contract version, and PASS, FAIL, BLOCKED or NOT RUN.
- A short log of AI-assisted work: what the tool did, who checked it, what was changed.
- A weekly status: done, next, blocked.
- Decisions in [decisions.md](decisions.md) and known limitations.

## 8. Code review checklist

- Does it stay inside the module?
- Can someone reach another person's record by changing an ID?
- What happens if the request is sent twice, or by two people at once?
- Does a raw response hold a field that this role may not see?
- Is one employee's own record protected from their HR or supervisor role?
- Is a leave quantity an exact decimal?
- Is the date the Phnom Penh date?
