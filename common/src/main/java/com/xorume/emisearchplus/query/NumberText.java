package com.xorume.emisearchplus.query;

/** Lê números escritos com separador de milhar ou vírgula decimal. */
public final class NumberText {
    private NumberText() {}

    /**
     * "1,000" = 1000, "1,000.5" = 1000.5, "1.000,5" = 1000.5, "1,5" = 1.5, "0,125" = 0.125.
     * "1.000" é ambíguo: vale 1000 só com dotGroups (textos de tooltip); senão o ponto é decimal.
     *
     * @throws NumberFormatException se não for um número
     */
    public static double parse(String raw, boolean dotGroups) {
        if (raw.matches("-?[1-9]\\d{0,2}(,\\d{3})+(\\.\\d+)?")) return Double.parseDouble(raw.replace(",", ""));
        if (raw.matches("-?[1-9]\\d{0,2}(\\.\\d{3})+,\\d+")) return Double.parseDouble(raw.replace(".", "").replace(',', '.'));
        if (raw.matches("-?[1-9]\\d{0,2}(\\.\\d{3}){" + (dotGroups ? 1 : 2) + ",}")) return Double.parseDouble(raw.replace(".", ""));
        return Double.parseDouble(raw.replace(',', '.'));
    }
}
