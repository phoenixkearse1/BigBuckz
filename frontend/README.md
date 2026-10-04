The project is in "mock mode" so you can inspect and click through the UI before backend controllers are ready


Username: `test`
Password: literally anything

It will also accept any non-empty username/password pair unless you intentionally enter `locked` as the username

`js/api.js` contains:

```js
export const USE_MOCK_API = true;
```

Leave this `true` till backend is ready

When the Spring Boot REST controllers are ready, change it to `false`, and `API_BASE_URL`

Supposed to look exactly like the figma  
Login uses username, not email  
Request Account includes address  
Forgot Password uses email + user ID, then security questions  

