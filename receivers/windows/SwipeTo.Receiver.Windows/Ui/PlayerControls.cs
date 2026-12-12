using Microsoft.UI;
using Microsoft.UI.Xaml;
using Microsoft.UI.Xaml.Controls;
using Microsoft.UI.Xaml.Controls.Primitives;
using Microsoft.UI.Xaml.Media;
using Windows.Media.Playback;

namespace SwipeTo.Receiver.Windows.Ui;

/// <summary>
/// The control bar over a video on the screen: title, time, seek bar, back/play/forward and volume.
/// It appears when the mouse moves or a key is pressed and fades out after a few seconds, so people
/// at the screen can control it too; every change also reaches the phone (it is the same player).
/// </summary>
internal sealed class PlayerControls
{
    private static readonly TimeSpan HideAfter = TimeSpan.FromSeconds(3);

    private readonly Border _bar;
    private readonly TextBlock _title = new() { FontSize = 20, Foreground = new SolidColorBrush(Colors.White), TextTrimming = TextTrimming.CharacterEllipsis };
    private readonly TextBlock _time = new() { FontSize = 14, Foreground = new SolidColorBrush(Colors.White), Opacity = 0.8, VerticalAlignment = VerticalAlignment.Center };
    private readonly Slider _seek = new() { Minimum = 0, Maximum = 1, StepFrequency = 1, IsThumbToolTipEnabled = false, VerticalAlignment = VerticalAlignment.Center };
    private readonly Slider _volume = new() { Minimum = 0, Maximum = 100, Width = 120, StepFrequency = 1, IsThumbToolTipEnabled = false, VerticalAlignment = VerticalAlignment.Center };
    private readonly FontIcon _playIcon = new() { Glyph = Pause, FontSize = 22 };
    private readonly DispatcherTimer _tick = new() { Interval = TimeSpan.FromMilliseconds(250) };
    private readonly DispatcherTimer _hide = new() { Interval = HideAfter };
    private MediaPlayer? _player;
    private bool _updating;

    private const string Play = "", Pause = "", Circle = "", Speaker = "";

    public PlayerControls()
    {
        var back = IconButton(SkipIcon(forward: false), "Back 10 seconds", () => SeekBy(-10_000));
        var play = new Button { Content = _playIcon, Width = 56, Height = 56, CornerRadius = new CornerRadius(28) };
        play.Style = (Style)Application.Current.Resources["AccentButtonStyle"];
        Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(play, "Play or pause");
        play.Click += (_, _) => TogglePlayRequested?.Invoke();
        var forward = IconButton(SkipIcon(forward: true), "Forward 10 seconds", () => SeekBy(10_000));

        _seek.ValueChanged += (_, e) =>
        {
            if (_updating) return;
            SeekRequested?.Invoke((long)e.NewValue);
            Poke();
        };
        _volume.ValueChanged += (_, e) =>
        {
            if (_updating) return;
            VolumeRequested?.Invoke((int)e.NewValue);
            Poke();
        };

        var buttons = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 12, VerticalAlignment = VerticalAlignment.Center };
        buttons.Children.Add(back);
        buttons.Children.Add(play);
        buttons.Children.Add(forward);

        var sound = new StackPanel { Orientation = Orientation.Horizontal, Spacing = 8, VerticalAlignment = VerticalAlignment.Center };
        sound.Children.Add(new FontIcon { Glyph = Speaker, FontSize = 18, Foreground = new SolidColorBrush(Colors.White) });
        sound.Children.Add(_volume);

        var bottom = new Grid { ColumnSpacing = 20 };
        bottom.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        bottom.ColumnDefinitions.Add(new ColumnDefinition { Width = new GridLength(1, GridUnitType.Star) });
        bottom.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        bottom.ColumnDefinitions.Add(new ColumnDefinition { Width = GridLength.Auto });
        Grid.SetColumn(_seek, 1);
        Grid.SetColumn(_time, 2);
        Grid.SetColumn(sound, 3);
        bottom.Children.Add(buttons);
        bottom.Children.Add(_seek);
        bottom.Children.Add(_time);
        bottom.Children.Add(sound);

        var content = new StackPanel { Spacing = 12, Padding = new Thickness(40, 28, 40, 32) };
        content.Children.Add(_title);
        content.Children.Add(bottom);
        _bar = new Border
        {
            Child = content,
            VerticalAlignment = VerticalAlignment.Bottom,
            Opacity = 0,
            IsHitTestVisible = false,
            Background = new LinearGradientBrush
            {
                StartPoint = new global::Windows.Foundation.Point(0, 0),
                EndPoint = new global::Windows.Foundation.Point(0, 1),
                GradientStops =
                {
                    new GradientStop { Color = global::Windows.UI.Color.FromArgb(0, 0, 0, 0), Offset = 0 },
                    new GradientStop { Color = global::Windows.UI.Color.FromArgb(0xD0, 0, 0, 0), Offset = 1 },
                },
            },
            OpacityTransition = new ScalarTransition { Duration = TimeSpan.FromMilliseconds(200) },
        };

        _tick.Tick += (_, _) => Refresh();
        _hide.Tick += (_, _) => Hide();
    }

    public UIElement Element => _bar;

    public event Action? TogglePlayRequested;
    public event Action<long>? SeekRequested;
    public event Action<int>? VolumeRequested;

    /// <summary>The video now on screen (null: none, e.g. a photo or YouTube, which has its own controls).</summary>
    public void Attach(MediaPlayer? player, string title, int volume)
    {
        _player = player;
        _title.Text = title;
        SetVolume(volume);
        if (player is null) Hide();
    }

    public void SetVolume(int volume)
    {
        _updating = true;
        _volume.Value = volume;
        _updating = false;
    }

    /// <summary>Mouse moved or a key was pressed: show the bar for a few seconds.</summary>
    public void Poke()
    {
        if (_player is null) return;
        Refresh();
        _bar.Opacity = 1;
        _bar.IsHitTestVisible = true;
        _tick.Start();
        _hide.Stop();
        _hide.Start();
    }

    public void SeekBy(long deltaMs)
    {
        if (_player is null) return;
        var session = _player.PlaybackSession;
        var target = Math.Clamp((long)session.Position.TotalMilliseconds + deltaMs, 0, (long)session.NaturalDuration.TotalMilliseconds);
        SeekRequested?.Invoke(target);
        Poke();
    }

    private void Hide()
    {
        _bar.Opacity = 0;
        _bar.IsHitTestVisible = false;
        _tick.Stop();
        _hide.Stop();
    }

    private void Refresh()
    {
        if (_player is null) return;
        try
        {
            var session = _player.PlaybackSession;
            var duration = session.NaturalDuration.TotalMilliseconds;
            var position = session.Position.TotalMilliseconds;
            _updating = true;
            _seek.Maximum = Math.Max(1, duration);
            _seek.Value = Math.Clamp(position, 0, _seek.Maximum);
            _updating = false;
            _time.Text = $"{Clock(position)} / {Clock(duration)}";
            _playIcon.Glyph = session.PlaybackState == MediaPlaybackState.Playing ? Pause : Play;
        }
        catch (ObjectDisposedException)
        {
            _player = null;
            Hide();
        }
    }

    /// <summary>A circular arrow with "10" in it (Windows' icon font only has a 30 s forward icon).</summary>
    private static UIElement SkipIcon(bool forward)
    {
        var icon = new Grid();
        var arrow = new FontIcon { Glyph = Circle, FontSize = 28, RenderTransformOrigin = new global::Windows.Foundation.Point(0.5, 0.5) };
        if (!forward) arrow.RenderTransform = new ScaleTransform { ScaleX = -1 }; // counter-clockwise for back
        icon.Children.Add(arrow);
        icon.Children.Add(new TextBlock
        {
            Text = "10",
            FontSize = 10,
            FontWeight = Microsoft.UI.Text.FontWeights.SemiBold,
            HorizontalAlignment = HorizontalAlignment.Center,
            VerticalAlignment = VerticalAlignment.Center,
        });
        return icon;
    }

    private static Button IconButton(UIElement content, string name, Action click)
    {
        var button = new Button
        {
            Content = content,
            Width = 48,
            Height = 48,
            CornerRadius = new CornerRadius(24),
            Background = new SolidColorBrush(global::Windows.UI.Color.FromArgb(0x33, 0xFF, 0xFF, 0xFF)),
            Foreground = new SolidColorBrush(Colors.White),
            BorderThickness = new Thickness(0),
        };
        Microsoft.UI.Xaml.Automation.AutomationProperties.SetName(button, name);
        button.Click += (_, _) => click();
        return button;
    }

    private static string Clock(double ms)
    {
        var t = TimeSpan.FromMilliseconds(Math.Max(0, ms));
        return t.TotalHours >= 1 ? t.ToString(@"h\:mm\:ss") : t.ToString(@"m\:ss");
    }
}
