import { isRouteErrorResponse, useRouteError } from 'react-router';
import { ButtonLink } from '../components/Button';
import { EmptyState, ErrorState } from '../components/States';

export function NotFoundPage() {
  return (
    <EmptyState
      title="Page not found"
      message="There is nothing at this address."
      action={<ButtonLink to="/">Go to the dashboard</ButtonLink>}
    />
  );
}

/** Shown when a page throws while rendering. */
export function RouteErrorPage() {
  const error = useRouteError();
  if (isRouteErrorResponse(error) && error.status === 404) return <NotFoundPage />;
  return (
    <ErrorState
      error={error}
      title="This page crashed"
      onRetry={() => {
        window.location.reload();
      }}
    />
  );
}
