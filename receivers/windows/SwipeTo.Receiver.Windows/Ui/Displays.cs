using Microsoft.UI.Windowing;

namespace SwipeTo.Receiver.Windows.Ui;

/// <summary>The PC's displays, for choosing where handed-off media plays (and where the screen glows).</summary>
internal static class Displays
{
    /// <summary>Every display, main one first, with a label such as "Display 2 · 3840×2160".</summary>
    public static List<(ulong Id, string Label)> All()
    {
        var primary = DisplayArea.Primary.DisplayId.Value;
        return DisplayArea.FindAll()
            .Select((area, i) => (area, i))
            .OrderByDescending(x => x.area.DisplayId.Value == primary)
            .Select(x => (x.area.DisplayId.Value,
                $"Display {x.i + 1} · {x.area.OuterBounds.Width}×{x.area.OuterBounds.Height}" + (x.area.DisplayId.Value == primary ? " (main)" : "")))
            .ToList();
    }

    /// <summary>The display with [id], or the main display when it is unset or no longer connected.</summary>
    public static DisplayArea Chosen(ulong? id) =>
        id is { } want ? DisplayArea.FindAll().FirstOrDefault(a => a.DisplayId.Value == want) ?? DisplayArea.Primary : DisplayArea.Primary;
}
