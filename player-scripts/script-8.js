var SubtitleManager = {
    settings: {},
    lastPlayerState: false,
    interfaceLock: false,

    GUI: function () {
        if (!this.interfaceLock) {
            this.interfaceLock = true;
            var CCOverlay = $('.cc-overlay');
            var CCDisplay = CCOverlay.css('display');
            if (CCDisplay == 'none') {
                this.setGUISettings(this.settings);
                CCOverlay.show();
                this.lastPlayerState = jwplayer().getState();
                jwplayer().pause();
            } else {
                CCOverlay.hide();
                if (this.lastPlayerState == 'playing') {
                    jwplayer().play();
                }
            }
            setTimeout(function () {
                SubtitleManager.interfaceLock = false;
            }, 200);
        }
    },

    getGUISettings: function () {
        return {
            color: $('#color').attr('value'),
            backgroundColor: $('#backgroundColor').attr('value'),
            windowColor: $('#windowColor').attr('value'),
            fontSize: $('#fontSize').val(),
            fontFamily: $('#fontFamily').val(),
            fontOpacity: $('#fontOpacity').val(),
            backgroundOpacity: $('#backgroundOpacity').val(),
            edgeStyle: $('#edgeStyle').val(),
            windowOpacity: $('#windowOpacity').val(),
        };
    },

    setGUISettings: function (settings) {
        this.updateColor('color', settings.color);
        $('#color').attr('value', settings.color);
        this.updateColor('backgroundColor', settings.backgroundColor);
        $('#backgroundColor').attr('value', settings.backgroundColor);
        this.updateColor('windowColor', settings.windowColor);
        $('#windowColor').attr('value', settings.windowColor);

        $('#fontSize').val(settings.fontSize);
        $('#fontSizeText').html(settings.fontSize + 'px');
        $('#fontFamily').val(settings.fontFamily);
        $('#fontOpacity').val(settings.fontOpacity);
        $('#fontOpacityText').html(settings.fontOpacity + '%');
        $('#backgroundOpacity').val(settings.backgroundOpacity);
        $('#backgroundOpacityText').html(settings.backgroundOpacity + '%');
        $('#edgeStyle').val(settings.edgeStyle);
        $('#windowOpacity').val(settings.windowOpacity);
        $('#windowOpacityText').html(settings.windowOpacity + '%');


        let colorRGBA = settings.color.replace('rgb', 'rgba').replace(')', ', ' + (settings.fontOpacity / 100) + ')');
        let backgroundColorRGBA = settings.backgroundColor.replace('rgb', 'rgba').replace(')', ', ' + (settings.backgroundOpacity / 100) + ')');


        let textShadow = 'none';
        switch (settings.edgeStyle) {
            case 'dropshadow':
                textShadow = 'rgba(0, 0, 0, 0.8) 0px 2px 1px';
                break;
            case 'raised':
                textShadow = 'rgba(0, 0, 0, 0.8) 0px 0px 5px, rgba(0, 0, 0, 0.8) 0px 1px 5px, rgba(0, 0, 0, 0.8) 0px 2px 5px';
                break;
            case 'depressed':
                textShadow = 'rgba(0, 0, 0, 0.8) 0px -2px 1px';
                break;
            case 'uniform':
                textShadow = 'rgba(0, 0, 0, 0.8) -2px 0px 1px, rgba(0, 0, 0, 0.8) 2px 0px 1px, rgba(0, 0, 0, 0.8) 0px -2px 1px, rgba(0, 0, 0, 0.8) 0px 2px 1px, rgba(0, 0, 0, 0.8) -1px 1px 1px, rgba(0, 0, 0, 0.8) 1px 1px 1px, rgba(0, 0, 0, 0.8) 1px -1px 1px, rgba(0, 0, 0, 0.8) 1px 1px 1px';
                break;
        }

        $('#cc-preview').css({
            'color': colorRGBA,
            'font-size': settings.fontSize + 'px',
            'font-family': settings.fontFamily,
            'background-color': backgroundColorRGBA,
            'background-clip': 'padding-box',
            'text-shadow': textShadow,
            'line-height': (parseInt(settings.fontSize) + 5) + 'px',
            'z-index': '3',
            'padding': '0px 3px 0px 3px'
        });

        let windowColorRGBA = settings.windowColor.replace('rgb', 'rgba').replace(')', ', ' + (settings.windowOpacity / 100) + ')');

        $('#cc-preview-bg').css({
            'position': 'absolute',
            'line-height': (parseInt(settings.fontSize) + 5) + 'px',
            'width': 'calc(100% - 32px)',
            'background-color': windowColorRGBA
        });
    },

    updateGUISettings: function () {
        let settings = SubtitleManager.getGUISettings();
        SubtitleManager.setGUISettings(settings);
    },

    apply: function () {
        jwplayer().setCaptions(this.settings);
    },

    load: function () {
        this.settings = this.getDefaultSettings();
        for (var key in this.settings) {
            var value = localStorage.getItem('cc-' + key);
            if (value) {
                this.settings[key] = value;
            }
        }
        this.apply();
    },

    save: function () {
        this.settings = this.getGUISettings();
        for (var key in this.settings) {
            localStorage.setItem('cc-' + key, this.settings[key]);
        }
        this.apply();
        this.GUI();
    },

    reset: function () {
        let settings = this.getDefaultSettings();
        this.setGUISettings(settings);
    },

    getDefaultSettings: function () {
        return {
            color: 'rgb(255, 255, 255)',
            fontSize: '16',
            fontFamily: 'Arial',
            fontOpacity: '100',
            backgroundColor: 'rgb(0, 0, 0)',
            backgroundOpacity: '0',
            edgeStyle: 'uniform',
            windowColor: 'rgb(0, 0, 0)',
            windowOpacity: '0'
        };
    },

    updateColor: function (id, color) {
        let container = document.getElementById(id);
        for (var i = 0; i < container.children.length; i++) {
            container.children[i].classList.remove('color-picker__color--active');
            if (container.children[i].style.backgroundColor == color) {
                container.children[i].classList.add('color-picker__color--active');
                $(container).attr('value', color);
            }
        }
    },
    updateColorEvent: function () {
        let parent = this.parentElement;
        let id = parent.getAttribute('id');
        let color = this.style.backgroundColor;
        SubtitleManager.updateColor(id, color);
        SubtitleManager.updateGUISettings();
    },
    setSubtitlePosition: function (position) {
        let video = document.getElementsByTagName('video')[0];
        let tracks = video.textTracks;
        for (let i = 0; i < video.textTracks.length; i++) {
            let cues = tracks[i].cues;
            if (cues == null) continue;
            let activeCues = tracks[i].activeCues;
            for (let c = 0; c < cues.length; c++) {
                cues[c].snapToLines = false;
                cues[c].line = position;
            }
            for (let c = 0; c < activeCues.length; c++) {
                activeCues[c].snapToLines = false;
                activeCues[c].line = position;
            }
        }
    },
    isSafari: function () {
        if (/^((?!chrome|android).)*safari/i.test(navigator.userAgent)) {
            return true;
        } else {
            return false;
        }
    },
    setup: function () {
        let wrapper = document.getElementsByClassName('jw-wrapper')[0];
        let cc = document.getElementsByClassName('cc-overlay')[0];
        wrapper.appendChild(cc);

        this.load();
        this.setSubtitlePosition(90);
        jwplayer().on('captionsChanged', function () {
            SubtitleManager.setSubtitlePosition(90);
        })
        $(".color-picker__color").click(SubtitleManager.updateColorEvent);
        $("#fontSize").on('input mousemove', SubtitleManager.updateGUISettings);
        $("#fontFamily").change(SubtitleManager.updateGUISettings);
        $("#fontOpacity").on('input mousemove', SubtitleManager.updateGUISettings);
        $("#backgroundOpacity").on('input mousemove', SubtitleManager.updateGUISettings);
        $("#edgeStyle").change(SubtitleManager.updateGUISettings);
        $("#windowOpacity").on('input mousemove', SubtitleManager.updateGUISettings);

		if(!window.mobileAndTabletCheck()) {
			jwplayer().addButton("../player/assets/jwplayer/subtitlemanager/subtitle-settings.svg", (player_language == "tr" ? "Altyazı Ayarları" : "Closed Captions"), function () {
				SubtitleManager.GUI();
			}, "subtitlemanager");
		}
    }
}