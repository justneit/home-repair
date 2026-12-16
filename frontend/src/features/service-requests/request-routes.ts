export const REQUEST_ROUTES = {
  list: '/customer/requests',
  create: '/customer/requests/new',
  detail: (id: number) => `/customer/requests/${id}`,
  edit: (id: number) => `/customer/requests/${id}/edit`,
};

/** Paths a customer may return to after signing in (lower-cased, without trailing slash). */
export const REQUEST_PATH_PATTERN = /^\/customer\/requests\/(?:new|\d+(?:\/edit)?)$/u;

export function createRequestLink(categoryId?: number) {
  return categoryId ? `${REQUEST_ROUTES.create}?category=${categoryId}` : REQUEST_ROUTES.create;
}
