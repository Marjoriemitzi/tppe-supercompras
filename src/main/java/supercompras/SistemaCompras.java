public void receberLista(String compradorId, Map<String, Integer> itens) {
        ValidadorEntrada.validarCompradorId(compradorId);
        if (itens == null) {
            return;
        }
        listas.put(compradorId, itens);
    }