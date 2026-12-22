# user-service

Spring Boot service providing user registration API.

Build & run:

```bash
cd user-service
mvn package
java -jar target/user-service-0.1.0.jar
```

For Vercel, set the project's Root Directory to `user-service`.
This directory's `vercel.json` builds the container from `Dockerfile.vercel`
and routes requests to the service. The container listens on `PORT` (defaulting
to 80).

API:
- POST /api/users/register
  - payload: { "name":"...","email":"...","password":"...","phone":"..." }
- GET /api/products
  - returns a paginated product collection matching the shared `Paginated<Product>` contract
  - optional query parameters: `category`, `tag`, `size`, `minPrice`, `maxPrice`, `search`, `sort`, `page`, and `limit`
  - `category` accepts a category slug or ID; `sort` accepts `price_asc`, `price_desc`, `newest`, or `popular`
- GET /api/products/{slug}
  - returns the active product matching the slug in the shared `Product` contract
- GET /api/settings/social
  - returns the most recently updated social settings matching the shared `SocialSettings` contract
- GET /api/public/categories, /api/public/banners, /api/public/testimonials, /api/public/settings/social
  - public catalog endpoints used by the admin panel; these retain the shared response shapes
- GET /api/admin/session, POST /api/admin/session, DELETE /api/admin/session
  - admin sign-in and session status/logout; successful sign-in sets the HTTP-only `twa_admin_session` cookie
- GET /api/admin/analytics/sales
- GET /api/admin/products, /api/admin/orders, /api/admin/users, /api/admin/banners, /api/admin/testimonials, /api/admin/settings/social
- POST, PATCH, and DELETE /api/admin/{products,users,banners,testimonials}
- PATCH /api/admin/orders/{id}, POST /api/admin/orders/{id}/ship, PATCH /api/admin/settings/social

Product reads are public and use the `products`, `product_images`, `product_sizes`, and `categories` tables. Social settings are read from `social_settings`.

Admin endpoints require `ADMIN_USERNAME`, `ADMIN_PASSWORD`, and `ADMIN_SESSION_SECRET` environment variables. Admin sessions are signed, expire after eight hours, and use a `Secure` cookie by default; set `ADMIN_COOKIE_SECURE=false` for local HTTP development (the `dev` profile does this automatically). The local admin product-list endpoint is `/api/admin/products`; the storefront's paginated `/api/products` endpoint remains public.

The default CORS allowlist includes the local storefront (`http://localhost:3001`) and admin panel (`http://localhost:3002`). Set `CORS_ALLOWED_ORIGINS` to a comma-separated list when using different frontend origins.
