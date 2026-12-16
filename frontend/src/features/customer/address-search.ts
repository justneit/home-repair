export function normalizeAddressSearch(value: string) {
  return value
    .toLowerCase()
    .normalize('NFD')
    .replace(/\p{M}/gu, '')
    .replace(/đ/gu, 'd')
    .trim()
    .replace(/\s+/gu, ' ');
}

export function streetSuggestions(input: string, streets: string[]) {
  const [, houseNumber = ''] = input.match(/^(\s*\d[\d\p{L}./-]*\s+)/u) ?? [];
  const query = normalizeAddressSearch(input.slice(houseNumber.length)).replace(
    /^(duong|pho)\s+/u,
    '',
  );
  if (query.length < 2) return [];
  const startsWith: string[] = [];
  const contains: string[] = [];
  for (const street of streets) {
    const name = normalizeAddressSearch(street).replace(/^(duong|pho)\s+/u, '');
    if (name.startsWith(query)) startsWith.push(street);
    else if (name.includes(query)) contains.push(street);
  }
  return [...startsWith, ...contains].slice(0, 8).map((street) => ({
    id: street,
    label: street,
    value: houseNumber + street,
  }));
}
