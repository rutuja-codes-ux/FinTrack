## Summary
<!-- Briefly describe what this PR changes and why. -->

## Type of change
- [ ] Bug fix
- [ ] New feature
- [ ] Refactor / performance improvement
- [ ] Documentation / CI / infrastructure

## Checklist
- [ ] Backend unit & integration tests pass (`cd backend && mvn -B verify`)
- [ ] Frontend Vitest & production PWA build pass (`cd frontend && npm test && npm run build`)
- [ ] Any database changes use a new versioned Flyway migration (`V6__...sql`) and pass Hibernate schema validation
- [ ] New endpoints are scoped to `SecurityUtils.currentUserId()` and documented
- [ ] UI changes preserve light/dark/AMOLED themes, Liquid Glass tokens, and `>= 44px` mobile touch targets

## Screenshots (if UI changed)
<!-- Attach desktop and mobile screenshots in light/dark mode if applicable. -->
