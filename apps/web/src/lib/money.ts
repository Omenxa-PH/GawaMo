const pesos = new Intl.NumberFormat("en-PH", { style: "currency", currency: "PHP" });

export function php(centavos: number) {
  if (!Number.isSafeInteger(centavos)) throw new RangeError("Expected integer centavos");
  return pesos.format(centavos / 100);
}
