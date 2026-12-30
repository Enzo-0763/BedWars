package fr.enzo.bedwars;

public final class Teams {
    /** Index de l'équipe la moins remplie, ou -1 si tout est plein. */
    static int pick(int[] sizes, int max) {
        int best = -1;
        for (int i = 0; i < sizes.length; i++)
            if (sizes[i] < max && (best < 0 || sizes[i] < sizes[best])) best = i;
        return best;
    }

    public static void main(String[] args) {
        assert pick(new int[]{0, 0, 0, 0}, 1) == 0;
        assert pick(new int[]{1, 0, 0, 0}, 1) == 1;
        assert pick(new int[]{2, 1, 2, 1}, 2) == 1;
        assert pick(new int[]{1, 1, 1, 1}, 1) == -1;
        System.out.println("OK");
    }
}
