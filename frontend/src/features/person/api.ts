import { request } from "../../shared/http";
export type Person = { id: string; externalRef: string; fullName: string; status: string };


export const searchPersons = (name: string) =>
  request<{ items: Person[] }>(`/api/v1/persons?name=${encodeURIComponent(name)}`);

export const registerPerson = (externalRef: string, fullName: string) =>
  request<Person>("/api/v1/persons", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ externalRef, fullName }),
  });