package product

import (
	"testing"

	"github.com/stretchr/testify/require"
)

func TestPricePrecision(t *testing.T) {
	for input, want := range map[string]string{"0": "0", "1.500": "1.5", "9.999999999999999999e16": "99999999999999999.99", "1000e-5": "0.01", "0e-2147483648": "0"} {
		value, err := ParsePrice(input)
		require.NoError(t, err, input)
		require.Equal(t, want, value.String())
	}
	for _, input := range []string{"1.501", "-1", "100000000000000000", "1e2147483647", "1e-2147483648", `"10"`} {
		_, err := ParsePrice(input)
		require.Error(t, err, input)
	}
}
