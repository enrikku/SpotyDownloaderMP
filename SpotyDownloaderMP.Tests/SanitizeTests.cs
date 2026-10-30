using SpotyDownloaderMP.Services;
using Xunit;

namespace SpotyDownloaderMP.Tests;

public class SanitizeTests
{
    [Theory]
    [InlineData("AC/DC", "AC_DC")]
    [InlineData("What?", "What_")]
    [InlineData("a:b*c\"d<e>f|g\\h", "a_b_c_d_e_f_g_h")]
    [InlineData("  Hola  ", "Hola")]
    [InlineData("Mr.", "Mr")]
    [InlineData("Album... ", "Album")]
    [InlineData("100% Pure", "100% Pure")]
    [InlineData("Tab\there", "Tab_here")]
    public void ReplacesInvalidCharacters(string input, string expected) =>
        Assert.Equal(expected, DownloadService.Sanitize(input));

    [Theory]
    [InlineData("")]
    [InlineData("   ")]
    [InlineData("...")]
    public void EmptyResultBecomesUnderscore(string input) =>
        Assert.Equal("_", DownloadService.Sanitize(input));

    [Theory]
    [InlineData("CON", "_CON")]
    [InlineData("nul", "_nul")]
    [InlineData("COM1", "_COM1")]
    [InlineData("LPT9.mp3", "_LPT9.mp3")]
    [InlineData("Console", "Console")]
    [InlineData("COM10", "COM10")]
    public void AvoidsWindowsReservedNames(string input, string expected) =>
        Assert.Equal(expected, DownloadService.Sanitize(input));
}
