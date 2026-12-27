export type Person = { id: string; externalRef: string; fullName: string; status: string };

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  const res = await fetch(url, init);
  if (!res.ok) {
    const problem = await res.json().catch(() => ({}));
    throw new Error(problem.errors?.join(", ") ?? problem.detail ?? "Request failed");
  }
  return res.json();
}

export const searchPersons = (name: string) =>
  request<{ items: Person[] }>(`/api/v1/persons?name=${encodeURIComponent(name)}`);

export const registerPerson = (externalRef: string, fullName: string) =>
  request<Person>("/api/v1/persons", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ externalRef, fullName }),
  });