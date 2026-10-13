# Integration Notes

The frontend is wired around the Sprint 1 API contract currently in the BigBuckz repository.

## Known contract gap

The contract defines:
- Approve pending request
- Reject pending request

but it does **not** currently define an endpoint for listing pending requests.

The prototype therefore uses mock data for the pending-request list until the backend team defines a route, for example:

`GET /api/admin/user-requests?status=PENDING`

Do not assume that exact route is final without team agreement.

## Backend controllers

At the time this prototype was prepared, the Spring Boot project contained models, repositories, and services, but the controller package on `main` did not yet expose the Sprint 1 REST endpoints.

That is why `js/api.js` defaults to mock mode.
