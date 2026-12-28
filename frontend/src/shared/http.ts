export async function request<T>(url: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  if (init.method && init.method !== "GET") {
    const csrf = await (await fetch("/api/v1/auth/csrf")).json();
    headers.set(csrf.headerName, csrf.token);
    if (typeof init.body === "string") headers.set("Content-Type", "application/json");
  }
  const res = await fetch(url, { ...init, headers });
  if (!res.ok) {
    const problem = await res.json().catch(() => ({}));
    throw new Error(problem.errors?.join(", ") ?? problem.detail ?? `Request failed (${res.status})`);
  }
  return (res.status === 204 ? undefined : await res.json()) as T;
}